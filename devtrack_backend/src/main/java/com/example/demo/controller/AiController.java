package com.example.demo.controller;

import com.example.demo.dto.*;
import com.example.demo.model.MockInterviewSession;
import com.example.demo.model.ResumeHistory;
import com.example.demo.security.UserDetailsImpl;
import com.example.demo.service.AiQuotaService;
import com.example.demo.service.AiSessionService;
import com.example.demo.service.GrokService;
import com.example.demo.service.PdfExportService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private static final int MAX_PAGE_SIZE = 100;

    @Autowired
    private GrokService grokService;

    @Autowired
    private AiSessionService aiSessionService;

    @Autowired
    private AiQuotaService aiQuotaService;

    @Autowired
    private PdfExportService pdfExportService;

    @GetMapping("/quota")
    public ResponseEntity<Map<String, Integer>> getQuota(
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        int limit = aiQuotaService.getDailyQuota();
        int used = aiQuotaService.getUsedToday(userDetails.getId());
        return ResponseEntity.ok(Map.of(
                "dailyLimit", limit,
                "usedToday", used,
                "remaining", Math.max(0, limit - used)));
    }

    /**
     * Generates resume bullet points and saves to history ONLY when the AI call
     * succeeds.
     */
    @PostMapping("/resume-bullets")
    public ResponseEntity<AiResponse> generateResumeBullets(
            @Valid @RequestBody AiRequest request,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        Long userId = userDetails.getId();
        aiQuotaService.reserveOrThrow(userId);
        String result;
        try {
            result = grokService.generateResumeBullets(
                    request.getRole(),
                    request.getExperience(),
                    request.getAdditionalContext());
        } catch (RuntimeException ex) {
            aiQuotaService.refund(userId);
            throw ex;
        }

        ResumeHistoryResponse saved = aiSessionService.saveResumeHistory(
                userId,
                request.getRole(),
                request.getExperience(),
                request.getAdditionalContext(),
                result);

        return ResponseEntity.ok(AiResponse.builder()
                .content(result)
                .historyId(saved.getId())
                .build());
    }

    @GetMapping("/resume-history")
    public ResponseEntity<PagedResponse<ResumeHistoryResponse>> getResumeHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(aiSessionService.getResumeHistories(userDetails.getId(), safePage(page, size)));
    }

    @DeleteMapping("/resume-history/{id}")
    public ResponseEntity<MessageResponse> deleteResumeHistory(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        aiSessionService.deleteResumeHistory(userDetails.getId(), id);
        return ResponseEntity.ok(new MessageResponse("Resume history deleted successfully."));
    }

    @PostMapping("/resume/export-pdf")
    public ResponseEntity<byte[]> exportResumePdf(
            @Valid @RequestBody ExportResumePdfRequest request,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        String name = request.getCandidateName();
        String email = request.getCandidateEmail();
        if ((name == null || name.isBlank()) && userDetails != null) {
            name = userDetails.getUsername();
            email = userDetails.getEmail();
        }

        byte[] pdfBytes = pdfExportService.generateResumePdf(
                name, email, request.getRole(), request.getExperience(), request.getBullets());

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"resume.pdf\"")
                .body(pdfBytes);
    }

    @GetMapping("/resume-history/{id}/pdf")
    public ResponseEntity<byte[]> downloadResumeHistoryPdf(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        ResumeHistory history = aiSessionService.getResumeHistoryEntity(userDetails.getId(), id);
        byte[] pdfBytes = pdfExportService.generateResumePdf(
                userDetails.getUsername(),
                userDetails.getEmail(),
                history.getRole(),
                history.getExperience(),
                history.getGeneratedBullets());

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"resume_" + id + ".pdf\"")
                .body(pdfBytes);
    }

    /**
     * Calls Groq first, then persists the interview session ONLY on success (no
     * orphan sessions).
     */
    @PostMapping("/interview/start")
    public ResponseEntity<AiResponse> startInterviewSession(
            @Valid @RequestBody InterviewRequest request,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        Long userId = userDetails.getId();
        aiQuotaService.reserveOrThrow(userId);
        String question;
        try {
            question = grokService.generateInterviewQuestion(request.getTopic(), request.getDifficulty());
        } catch (RuntimeException ex) {
            aiQuotaService.refund(userId);
            throw ex;
        }

        MockInterviewSession session = aiSessionService.startInterviewSession(
                userId, request.getTopic(), request.getDifficulty());

        return ResponseEntity.ok(AiResponse.builder()
                .content(question)
                .sessionId(session.getId())
                .build());
    }

    @PostMapping("/interview/question")
    public ResponseEntity<AiResponse> getInterviewQuestion(
            @Valid @RequestBody InterviewRequest request,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        Long userId = userDetails.getId();
        aiQuotaService.reserveOrThrow(userId);
        String result;
        try {
            result = grokService.generateInterviewQuestion(request.getTopic(), request.getDifficulty());
        } catch (RuntimeException ex) {
            aiQuotaService.refund(userId);
            throw ex;
        }
        return ResponseEntity.ok(new AiResponse(result));
    }

    /**
     * Evaluates answer and saves round ONLY when evaluation succeeds.
     */
    @PostMapping("/interview/evaluate")
    public ResponseEntity<AiResponse> evaluateAnswer(
            @Valid @RequestBody InterviewRequest request,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        Long userId = userDetails.getId();
        aiQuotaService.reserveOrThrow(userId);
        String feedback;
        try {
            feedback = grokService.evaluateAnswer(
                    request.getPreviousQuestion(),
                    request.getUserAnswer(),
                    request.getTopic());
        } catch (RuntimeException ex) {
            aiQuotaService.refund(userId);
            throw ex;
        }

        if (request.getSessionId() != null) {
            aiSessionService.saveInterviewRound(
                    userId,
                    request.getSessionId(),
                    request.getPreviousQuestion(),
                    request.getUserAnswer(),
                    feedback);
        }

        return ResponseEntity.ok(AiResponse.builder()
                .content(feedback)
                .sessionId(request.getSessionId())
                .build());
    }

    @GetMapping("/interview-history")
    public ResponseEntity<PagedResponse<InterviewSessionResponse>> getInterviewHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(aiSessionService.getInterviewSessions(userDetails.getId(), safePage(page, size)));
    }

    @GetMapping("/interview-history/{id}")
    public ResponseEntity<InterviewSessionResponse> getInterviewSession(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(aiSessionService.getInterviewSession(userDetails.getId(), id));
    }

    @DeleteMapping("/interview-history/{id}")
    public ResponseEntity<MessageResponse> deleteInterviewSession(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        aiSessionService.deleteInterviewSession(userDetails.getId(), id);
        return ResponseEntity.ok(new MessageResponse("Interview session deleted successfully."));
    }

    private Pageable safePage(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        return PageRequest.of(safePage, safeSize);
    }
}
