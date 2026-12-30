package com.example.demo.service;

import com.example.demo.dto.*;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.model.*;
import com.example.demo.repository.MockInterviewRoundRepository;
import com.example.demo.repository.MockInterviewSessionRepository;
import com.example.demo.repository.ResumeHistoryRepository;
import com.example.demo.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AiSessionService {

        @Autowired
        private ResumeHistoryRepository resumeHistoryRepository;

        @Autowired
        private MockInterviewSessionRepository interviewSessionRepository;

        @Autowired
        private MockInterviewRoundRepository interviewRoundRepository;

        @Autowired
        private UserRepository userRepository;

        // ── Resume History ─────────────────────────────────────────────────────────

        @Transactional
        public ResumeHistoryResponse saveResumeHistory(Long userId, String role, String experience, String context,
                        String bullets) {
                User user = userRepository.findById(userId)
                                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

                ResumeHistory history = ResumeHistory.builder()
                                .user(user)
                                .role(role)
                                .experience(experience)
                                .additionalContext(context)
                                .generatedBullets(bullets)
                                .createdAt(LocalDateTime.now())
                                .build();

                ResumeHistory saved = resumeHistoryRepository.save(history);
                return mapToResumeResponse(saved);
        }

        @Transactional(readOnly = true)
        public PagedResponse<ResumeHistoryResponse> getResumeHistories(Long userId, Pageable pageable) {
                Page<ResumeHistoryResponse> page = resumeHistoryRepository
                                .findByUserIdOrderByCreatedAtDesc(userId, pageable)
                                .map(this::mapToResumeResponse);
                return PagedResponse.from(page);
        }

        @Transactional(readOnly = true)
        public ResumeHistory getResumeHistoryEntity(Long userId, Long id) {
                return resumeHistoryRepository.findByIdAndUserId(id, userId)
                                .orElseThrow(() -> new ResourceNotFoundException("Resume history not found."));
        }

        @Transactional
        public void deleteResumeHistory(Long userId, Long id) {
                ResumeHistory item = getResumeHistoryEntity(userId, id);
                resumeHistoryRepository.delete(item);
        }

        private ResumeHistoryResponse mapToResumeResponse(ResumeHistory entity) {
                return ResumeHistoryResponse.builder()
                                .id(entity.getId())
                                .role(entity.getRole())
                                .experience(entity.getExperience())
                                .additionalContext(entity.getAdditionalContext())
                                .generatedBullets(entity.getGeneratedBullets())
                                .createdAt(entity.getCreatedAt())
                                .build();
        }

        // ── Mock Interview History (LAZY + batch-fetched rounds — zero N+1) ────────

        @Transactional
        public MockInterviewSession startInterviewSession(Long userId, String topic, String difficulty) {
                User user = userRepository.findById(userId)
                                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

                MockInterviewSession session = MockInterviewSession.builder()
                                .user(user)
                                .topic(topic)
                                .difficulty(difficulty != null ? difficulty : "Medium")
                                .createdAt(LocalDateTime.now())
                                .build();

                return interviewSessionRepository.save(session);
        }

        @Transactional
        public MockInterviewRound saveInterviewRound(Long userId, Long sessionId, String question, String userAnswer,
                        String feedback) {
                MockInterviewSession session = interviewSessionRepository.findByIdAndUserId(sessionId, userId)
                                .orElseThrow(() -> new ResourceNotFoundException("Interview session not found."));

                int nextRound = interviewRoundRepository.countBySessionId(sessionId) + 1;
                MockInterviewRound round = MockInterviewRound.builder()
                                .session(session)
                                .roundNumber(nextRound)
                                .question(question)
                                .userAnswer(userAnswer)
                                .feedback(feedback)
                                .answeredAt(LocalDateTime.now())
                                .build();

                return interviewRoundRepository.save(round);
        }

        @Transactional(readOnly = true)
        public PagedResponse<InterviewSessionResponse> getInterviewSessions(Long userId, Pageable pageable) {
                Page<MockInterviewSession> page = interviewSessionRepository
                                .findByUserIdOrderByCreatedAtDesc(userId, pageable);

                List<Long> sessionIds = page.getContent().stream()
                                .map(MockInterviewSession::getId)
                                .toList();

                // Single batch query for all rounds on the page — zero N+1 queries!
                Map<Long, List<MockInterviewRound>> roundsBySession = sessionIds.isEmpty()
                                ? Map.of()
                                : interviewRoundRepository
                                                .findBySessionIdInOrderBySessionIdAscRoundNumberAsc(sessionIds)
                                                .stream()
                                                .collect(Collectors.groupingBy(r -> r.getSession().getId()));

                Page<InterviewSessionResponse> mapped = page.map(session -> mapToSessionResponse(session,
                                roundsBySession.getOrDefault(session.getId(), List.of())));
                return PagedResponse.from(mapped);
        }

        @Transactional(readOnly = true)
        public InterviewSessionResponse getInterviewSession(Long userId, Long sessionId) {
                MockInterviewSession session = interviewSessionRepository.findWithRoundsByIdAndUserId(sessionId, userId)
                                .orElseThrow(() -> new ResourceNotFoundException("Interview session not found."));
                return mapToSessionResponse(session, session.getRounds());
        }

        @Transactional
        public void deleteInterviewSession(Long userId, Long sessionId) {
                MockInterviewSession session = interviewSessionRepository.findByIdAndUserId(sessionId, userId)
                                .orElseThrow(() -> new ResourceNotFoundException("Interview session not found."));
                interviewSessionRepository.delete(session);
        }

        private InterviewSessionResponse mapToSessionResponse(MockInterviewSession session,
                        List<MockInterviewRound> rounds) {
                List<InterviewRoundDto> roundDtos = rounds.stream()
                                .map(r -> InterviewRoundDto.builder()
                                                .id(r.getId())
                                                .roundNumber(r.getRoundNumber())
                                                .question(r.getQuestion())
                                                .userAnswer(r.getUserAnswer())
                                                .feedback(r.getFeedback())
                                                .answeredAt(r.getAnsweredAt())
                                                .build())
                                .toList();

                return InterviewSessionResponse.builder()
                                .id(session.getId())
                                .topic(session.getTopic())
                                .difficulty(session.getDifficulty())
                                .createdAt(session.getCreatedAt())
                                .rounds(roundDtos)
                                .build();
        }
}
