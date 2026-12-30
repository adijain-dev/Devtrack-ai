package com.example.demo.service;

import com.example.demo.dto.CodingProfileStatsDto;
import com.example.demo.dto.SyncProfileRequest;
import com.example.demo.exception.ExternalServiceException;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.model.DsaCategory;
import com.example.demo.model.DsaDifficulty;
import com.example.demo.model.DsaTopic;
import com.example.demo.model.Notification;
import com.example.demo.model.User;
import com.example.demo.repository.DsaTopicRepository;
import com.example.demo.repository.NotificationRepository;
import com.example.demo.repository.UserRepository;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriUtils;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Syncs real coding profile statistics and real accepted submissions from
 * LeetCode (official GraphQL API) and Codeforces (official REST API).
 * Never fabricates stats or inserts hardcoded problem lists.
 */
@Service
public class CodingProfileSyncService {

    private static final Logger logger = LoggerFactory.getLogger(CodingProfileSyncService.class);
    private static final Pattern SAFE_HANDLE = Pattern.compile("^[A-Za-z0-9_.-]{1,64}$");
    private static final String LEETCODE_GRAPHQL_URL = "https://leetcode.com/graphql";

    private final RestTemplate restTemplate;

    @Autowired
    private DsaTopicRepository dsaTopicRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    public CodingProfileSyncService(RestTemplateBuilder builder) {
        this.restTemplate = builder
                .connectTimeout(Duration.ofSeconds(5))
                .readTimeout(Duration.ofSeconds(10))
                .build();
    }

    // ── Typed API Response Records ────────────────────────────────────

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record LeetCodeGraphQlResponse(LeetCodeData data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record LeetCodeData(LeetCodeUser matchedUser, List<LeetCodeSubmission> recentAcSubmissionList) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record LeetCodeUser(LeetCodeProfile profile, LeetCodeSubmitStats submitStatsGlobal) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record LeetCodeProfile(Integer ranking) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record LeetCodeSubmitStats(List<LeetCodeCount> acSubmissionNum) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record LeetCodeCount(String difficulty, Integer count) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record LeetCodeSubmission(String title, String titleSlug, String timestamp) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CodeforcesUserInfoResponse(String status, List<CodeforcesUser> result) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CodeforcesUser(Integer rating, String rank) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CodeforcesStatusResponse(String status, List<CodeforcesSubmission> result) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CodeforcesSubmission(String verdict, Long creationTimeSeconds, CodeforcesProblem problem) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CodeforcesProblem(Integer contestId, String index, String name, Integer rating, List<String> tags) {
    }

    private record ImportedProblem(
            String name,
            DsaCategory category,
            DsaDifficulty difficulty,
            String url,
            LocalDate solvedDate,
            String platform,
            String notes) {
    }

    // ── Entry Point (NO DB transaction held during HTTP calls!) ───────

    public CodingProfileStatsDto syncProfile(Long userId, SyncProfileRequest request) {
        String platform = request.getPlatform().trim().toUpperCase(Locale.ROOT);
        String username = request.getUsername().trim();

        if (!SAFE_HANDLE.matcher(username).matches()) {
            throw new IllegalArgumentException(
                    "Username may only contain letters, numbers, '.', '_', and '-' (max 64 chars).");
        }

        if ("LEETCODE".equals(platform)) {
            return syncLeetCode(userId, username, request.isImportProblems());
        } else if ("CODEFORCES".equals(platform)) {
            return syncCodeforces(userId, username, request.isImportProblems());
        } else {
            throw new IllegalArgumentException("Unsupported platform: " + platform + ". Use LEETCODE or CODEFORCES.");
        }
    }

    private CodingProfileStatsDto syncLeetCode(Long userId, String username, boolean importProblems) {
        String query = """
                query getUserProfile($username: String!, $limit: Int!) {
                  matchedUser(username: $username) {
                    profile { ranking }
                    submitStatsGlobal {
                      acSubmissionNum { difficulty count }
                    }
                  }
                  recentAcSubmissionList(username: $username, limit: $limit) {
                    title
                    titleSlug
                    timestamp
                  }
                }
                """;

        Map<String, Object> body = Map.of(
                "query", query,
                "variables", Map.of("username", username, "limit", importProblems ? 20 : 0));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Referer", "https://leetcode.com/");
        headers.set("User-Agent", "DevTrackAI/1.0");

        LeetCodeGraphQlResponse response;
        try {
            response = restTemplate.postForEntity(
                    LEETCODE_GRAPHQL_URL,
                    new HttpEntity<>(body, headers),
                    LeetCodeGraphQlResponse.class).getBody();
        } catch (ResourceAccessException ex) {
            throw mapUpstreamAccessException("LeetCode", ex);
        } catch (HttpStatusCodeException ex) {
            logger.warn("LeetCode GraphQL returned status={} for handle={}", ex.getStatusCode().value(), username);
            throw new ExternalServiceException(
                    HttpStatus.BAD_GATEWAY,
                    "leetcode_error",
                    "Could not fetch data from LeetCode right now. Please try again later.",
                    ex);
        }

        if (response == null || response.data() == null || response.data().matchedUser() == null) {
            throw new ResourceNotFoundException("LeetCode user '" + username + "' was not found.");
        }

        LeetCodeUser lcUser = response.data().matchedUser();
        int totalSolved = 0, easySolved = 0, mediumSolved = 0, hardSolved = 0;
        if (lcUser.submitStatsGlobal() != null && lcUser.submitStatsGlobal().acSubmissionNum() != null) {
            for (LeetCodeCount c : lcUser.submitStatsGlobal().acSubmissionNum()) {
                if (c.difficulty() == null || c.count() == null)
                    continue;
                switch (c.difficulty().toUpperCase(Locale.ROOT)) {
                    case "ALL" -> totalSolved = c.count();
                    case "EASY" -> easySolved = c.count();
                    case "MEDIUM" -> mediumSolved = c.count();
                    case "HARD" -> hardSolved = c.count();
                    default -> {
                    }
                }
            }
        }
        String ranking = (lcUser.profile() != null && lcUser.profile().ranking() != null)
                ? String.valueOf(lcUser.profile().ranking())
                : "N/A";

        List<ImportedProblem> toImport = new ArrayList<>();
        if (importProblems && response.data().recentAcSubmissionList() != null) {
            Set<String> seen = new HashSet<>();
            for (LeetCodeSubmission sub : response.data().recentAcSubmissionList()) {
                if (sub.title() == null || sub.titleSlug() == null)
                    continue;
                if (!seen.add(sub.title().toLowerCase(Locale.ROOT)))
                    continue;

                LocalDate solvedDate = LocalDate.now(ZoneOffset.UTC);
                if (sub.timestamp() != null) {
                    try {
                        solvedDate = Instant.ofEpochSecond(Long.parseLong(sub.timestamp()))
                                .atZone(ZoneOffset.UTC).toLocalDate();
                    } catch (NumberFormatException ignored) {
                    }
                }

                toImport.add(new ImportedProblem(
                        sub.title(),
                        DsaCategory.OTHER,
                        DsaDifficulty.MEDIUM,
                        "https://leetcode.com/problems/" + sub.titleSlug() + "/",
                        solvedDate,
                        "LEETCODE",
                        "Imported from LeetCode recent accepted submissions. Edit category/difficulty if needed."));
            }
        }

        List<String> importedNames = persistSyncedData(
                userId, "LEETCODE", username, toImport,
                String.format("Synced LeetCode '%s': %d solved (%dE/%dM/%dH). Imported %%d new problems.",
                        username, totalSolved, easySolved, mediumSolved, hardSolved),
                "LeetCode Synced");

        return CodingProfileStatsDto.builder()
                .platform("LEETCODE")
                .username(username)
                .totalSolved(totalSolved)
                .easySolved(easySolved)
                .mediumSolved(mediumSolved)
                .hardSolved(hardSolved)
                .ranking(ranking)
                .importedCount(importedNames.size())
                .recentSolvedTopics(importedNames)
                .build();
    }

    private CodingProfileStatsDto syncCodeforces(Long userId, String handle, boolean importProblems) {
        String encodedHandle = UriUtils.encodeQueryParam(handle, StandardCharsets.UTF_8);

        CodeforcesUserInfoResponse infoRes;
        try {
            String url = "https://codeforces.com/api/user.info?handles=" + encodedHandle;
            infoRes = restTemplate.getForEntity(url, CodeforcesUserInfoResponse.class).getBody();
        } catch (ResourceAccessException ex) {
            throw mapUpstreamAccessException("Codeforces", ex);
        } catch (HttpStatusCodeException ex) {
            if (ex.getStatusCode().value() == 400) {
                throw new ResourceNotFoundException("Codeforces handle '" + handle + "' was not found.");
            }
            logger.warn("Codeforces user.info returned status={} for handle={}", ex.getStatusCode().value(), handle);
            throw new ExternalServiceException(
                    HttpStatus.BAD_GATEWAY,
                    "codeforces_error",
                    "Could not fetch data from Codeforces right now. Please try again later.",
                    ex);
        }

        if (infoRes == null || !"OK".equals(infoRes.status())
                || infoRes.result() == null || infoRes.result().isEmpty()) {
            throw new ResourceNotFoundException("Codeforces handle '" + handle + "' was not found.");
        }

        CodeforcesUser cfUser = infoRes.result().get(0);
        Integer rating = cfUser.rating();
        String rank = cfUser.rank() != null ? cfUser.rank() : "unrated";

        List<ImportedProblem> toImport = new ArrayList<>();
        int solvedCountFromSubmissions = 0;

        if (importProblems) {
            CodeforcesStatusResponse statusRes;
            try {
                String url = "https://codeforces.com/api/user.status?handle=" + encodedHandle + "&from=1&count=100";
                statusRes = restTemplate.getForEntity(url, CodeforcesStatusResponse.class).getBody();
            } catch (ResourceAccessException ex) {
                throw mapUpstreamAccessException("Codeforces", ex);
            } catch (HttpStatusCodeException ex) {
                logger.warn("Codeforces user.status returned status={} for handle={}", ex.getStatusCode().value(),
                        handle);
                throw new ExternalServiceException(
                        HttpStatus.BAD_GATEWAY,
                        "codeforces_error",
                        "Could not fetch submissions from Codeforces right now. Please try again later.",
                        ex);
            }

            if (statusRes != null && "OK".equals(statusRes.status()) && statusRes.result() != null) {
                Set<String> seenProblems = new HashSet<>();
                for (CodeforcesSubmission sub : statusRes.result()) {
                    if (!"OK".equals(sub.verdict()) || sub.problem() == null || sub.problem().name() == null) {
                        continue;
                    }
                    CodeforcesProblem p = sub.problem();
                    String key = (p.contestId() != null ? p.contestId() : "")
                            + (p.index() != null ? p.index() : p.name());
                    if (!seenProblems.add(key))
                        continue;

                    solvedCountFromSubmissions++;
                    if (toImport.size() >= 20)
                        continue;

                    String label = (p.contestId() != null && p.index() != null)
                            ? p.name() + " (" + p.contestId() + p.index() + ")"
                            : p.name();
                    String problemUrl = (p.contestId() != null && p.index() != null)
                            ? "https://codeforces.com/problemset/problem/" + p.contestId() + "/" + p.index()
                            : null;
                    LocalDate solvedDate = (sub.creationTimeSeconds() != null)
                            ? Instant.ofEpochSecond(sub.creationTimeSeconds()).atZone(ZoneOffset.UTC).toLocalDate()
                            : LocalDate.now(ZoneOffset.UTC);

                    toImport.add(new ImportedProblem(
                            label,
                            mapCodeforcesCategory(p.tags()),
                            mapCodeforcesDifficulty(p.rating()),
                            problemUrl,
                            solvedDate,
                            "CODEFORCES",
                            "Imported from Codeforces accepted submissions."));
                }
            }
        }

        List<String> importedNames = persistSyncedData(
                userId, "CODEFORCES", handle, toImport,
                String.format("Synced Codeforces '%s': Rating %s (%s). Imported %%d new problems.",
                        handle, rating != null ? rating : "unrated", rank),
                "Codeforces Synced");

        return CodingProfileStatsDto.builder()
                .platform("CODEFORCES")
                .username(handle)
                .rating(rating)
                .rank(rank)
                .totalSolved(solvedCountFromSubmissions)
                .importedCount(importedNames.size())
                .recentSolvedTopics(importedNames)
                .build();
    }

    protected List<String> persistSyncedData(
            Long userId,
            String platform,
            String username,
            List<ImportedProblem> problems,
            String notificationFormat,
            String notificationTitle) {
        return transactionTemplate.execute(status -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));

            if ("LEETCODE".equals(platform)) {
                user.setLeetcodeUsername(username);
            } else {
                user.setCodeforcesHandle(username);
            }
            userRepository.save(user);

            List<String> importedNames = new ArrayList<>();
            for (ImportedProblem p : problems) {
                if (dsaTopicRepository.findByUserIdAndTopicNameIgnoreCase(userId, p.name()).isPresent()) {
                    continue;
                }
                DsaTopic topic = new DsaTopic();
                topic.setUser(user);
                topic.setTopicName(p.name());
                topic.setCategory(p.category());
                topic.setDifficulty(p.difficulty());
                topic.setSolved(true);
                topic.setSolvedDate(p.solvedDate());
                topic.setNextRevisionDate(LocalDate.now(ZoneOffset.UTC).plusDays(7));
                topic.setRevisionIntervalDays(7);
                topic.setPlatform(p.platform());
                topic.setProblemUrl(p.url());
                topic.setNotes(p.notes());
                topic.setPracticeCount(1);
                dsaTopicRepository.save(topic);
                importedNames.add(p.name());
            }

            notificationRepository.save(new Notification(
                    user,
                    notificationTitle,
                    String.format(notificationFormat, importedNames.size())));
            return importedNames;
        });
    }

    private ExternalServiceException mapUpstreamAccessException(String provider, ResourceAccessException ex) {
        if (ex.getCause() instanceof SocketTimeoutException) {
            logger.warn("{} API timeout: {}", provider, ex.getMessage());
            return new ExternalServiceException(
                    HttpStatus.GATEWAY_TIMEOUT,
                    provider.toLowerCase(Locale.ROOT) + "_timeout",
                    provider + " took too long to respond. Please try again later.",
                    ex);
        }
        logger.warn("{} API unreachable: {}", provider, ex.getMessage());
        return new ExternalServiceException(
                HttpStatus.SERVICE_UNAVAILABLE,
                provider.toLowerCase(Locale.ROOT) + "_unreachable",
                "Could not reach " + provider + ". Please try again later.",
                ex);
    }

    private DsaDifficulty mapCodeforcesDifficulty(Integer rating) {
        if (rating == null || rating < 1200)
            return DsaDifficulty.EASY;
        if (rating < 1700)
            return DsaDifficulty.MEDIUM;
        return DsaDifficulty.HARD;
    }

    private DsaCategory mapCodeforcesCategory(List<String> tags) {
        if (tags == null || tags.isEmpty())
            return DsaCategory.OTHER;
        for (String tag : tags) {
            String t = tag.toLowerCase(Locale.ROOT);
            if (t.contains("dp"))
                return DsaCategory.DP;
            if (t.contains("graph") || t.contains("dfs") || t.contains("shortest"))
                return DsaCategory.GRAPHS;
            if (t.contains("tree"))
                return DsaCategory.TREES;
            if (t.contains("greedy"))
                return DsaCategory.GREEDY;
            if (t.contains("sort"))
                return DsaCategory.SORTING;
            if (t.contains("string"))
                return DsaCategory.STRINGS;
            if (t.contains("two pointers") || t.contains("binary search") || t.contains("data structures")) {
                return DsaCategory.ARRAYS;
            }
        }
        return DsaCategory.OTHER;
    }
}
