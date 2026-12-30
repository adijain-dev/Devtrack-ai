package com.example.demo.service;

import com.example.demo.dto.DsaTopicRequest;
import com.example.demo.dto.DsaTopicResponse;
import com.example.demo.dto.PagedResponse;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.model.DsaTopic;
import com.example.demo.model.Notification;
import com.example.demo.model.User;
import com.example.demo.repository.DsaTopicRepository;
import com.example.demo.repository.NotificationRepository;
import com.example.demo.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
public class DsaTopicService {

        @Autowired
        private DsaTopicRepository dsaTopicRepository;

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private NotificationRepository notificationRepository;

        @Transactional(readOnly = true)
        public PagedResponse<DsaTopicResponse> getAllTopics(Long userId, Pageable pageable) {
                Page<DsaTopicResponse> page = dsaTopicRepository.findByUserId(userId, pageable)
                                .map(this::mapToResponse);
                return PagedResponse.from(page);
        }

        @Transactional
        public DsaTopicResponse createTopic(Long userId, DsaTopicRequest request) {
                User user = userRepository.findById(userId)
                                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

                DsaTopic topic = new DsaTopic();
                topic.setUser(user);
                topic.setTopicName(request.getTopicName());
                topic.setCategory(request.getCategory());
                topic.setDifficulty(request.getDifficulty());
                topic.setSolved(request.isSolved());
                topic.setSolvedDate(request.getSolvedDate());
                topic.setPlatform(request.getPlatform() != null ? request.getPlatform() : "MANUAL");
                topic.setProblemUrl(request.getProblemUrl());
                topic.setNotes(request.getNotes());
                topic.setPracticeCount(request.getPracticeCount());

                if (topic.isSolved()) {
                        if (topic.getSolvedDate() == null)
                                topic.setSolvedDate(LocalDate.now());
                        int interval = (request.getRevisionIntervalDays() != null) ? request.getRevisionIntervalDays()
                                        : 7;
                        topic.setRevisionIntervalDays(interval);
                        topic.setNextRevisionDate(request.getNextRevisionDate() != null
                                        ? request.getNextRevisionDate()
                                        : LocalDate.now().plusDays(interval));
                }

                DsaTopic saved = dsaTopicRepository.save(topic);

                notificationRepository.save(new Notification(
                                user,
                                "DSA Question Added",
                                String.format("Added practice topic: %s (%s).", saved.getTopicName(),
                                                saved.getDifficulty())));

                return mapToResponse(saved);
        }

        @Transactional
        public DsaTopicResponse updateTopic(Long userId, Long topicId, DsaTopicRequest request) {
                User user = userRepository.findById(userId)
                                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
                DsaTopic topic = dsaTopicRepository.findByIdAndUserId(topicId, userId)
                                .orElseThrow(() -> new ResourceNotFoundException("DSA topic not found."));

                boolean oldSolved = topic.isSolved();

                topic.setTopicName(request.getTopicName());
                topic.setCategory(request.getCategory());
                topic.setDifficulty(request.getDifficulty());
                topic.setSolved(request.isSolved());
                topic.setSolvedDate(request.getSolvedDate());
                if (request.getPlatform() != null)
                        topic.setPlatform(request.getPlatform());
                if (request.getProblemUrl() != null)
                        topic.setProblemUrl(request.getProblemUrl());
                topic.setNotes(request.getNotes());
                topic.setPracticeCount(request.getPracticeCount());

                if (topic.isSolved()) {
                        if (topic.getSolvedDate() == null)
                                topic.setSolvedDate(LocalDate.now());
                        if (topic.getNextRevisionDate() == null || !oldSolved) {
                                int interval = (topic.getRevisionIntervalDays() != null)
                                                ? topic.getRevisionIntervalDays()
                                                : 7;
                                topic.setRevisionIntervalDays(interval);
                                topic.setNextRevisionDate(LocalDate.now().plusDays(interval));
                        }
                }

                DsaTopic updated = dsaTopicRepository.save(topic);

                if (!oldSolved && updated.isSolved()) {
                        notificationRepository.save(new Notification(
                                        user,
                                        "DSA Solved!",
                                        String.format("You solved '%s' in %s. Next revision scheduled for %s.",
                                                        updated.getTopicName(), updated.getCategory(),
                                                        updated.getNextRevisionDate())));
                }

                return mapToResponse(updated);
        }

        @Transactional(readOnly = true)
        public PagedResponse<DsaTopicResponse> getTopicsDueForRevision(Long userId, Pageable pageable) {
                Page<DsaTopicResponse> page = dsaTopicRepository
                                .findByUserIdAndSolvedTrueAndNextRevisionDateLessThanEqualOrderByNextRevisionDateAsc(
                                                userId, LocalDate.now(), pageable)
                                .map(this::mapToResponse);
                return PagedResponse.from(page);
        }

        @Transactional
        public DsaTopicResponse reviewTopic(Long userId, Long topicId) {
                User user = userRepository.findById(userId)
                                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
                DsaTopic topic = dsaTopicRepository.findByIdAndUserId(topicId, userId)
                                .orElseThrow(() -> new ResourceNotFoundException("DSA topic not found."));

                // Spaced Repetition Progression: 7d -> 14d -> 30d -> 60d
                int currentInterval = (topic.getRevisionIntervalDays() != null) ? topic.getRevisionIntervalDays() : 7;
                int nextInterval = currentInterval <= 7 ? 14 : (currentInterval <= 14 ? 30 : 60);

                topic.setPracticeCount(topic.getPracticeCount() + 1);
                topic.setRevisionIntervalDays(nextInterval);
                topic.setNextRevisionDate(LocalDate.now().plusDays(nextInterval));
                DsaTopic saved = dsaTopicRepository.save(topic);

                notificationRepository.save(new Notification(
                                user,
                                "Revision Completed",
                                String.format("Reviewed '%s'. Next revision in %d days (%s).",
                                                saved.getTopicName(), nextInterval, saved.getNextRevisionDate())));

                return mapToResponse(saved);
        }

        @Transactional
        public void deleteTopic(Long userId, Long topicId) {
                DsaTopic topic = dsaTopicRepository.findByIdAndUserId(topicId, userId)
                                .orElseThrow(() -> new ResourceNotFoundException("DSA topic not found."));
                dsaTopicRepository.delete(topic);
        }

        private DsaTopicResponse mapToResponse(DsaTopic topic) {
                DsaTopicResponse response = new DsaTopicResponse();
                response.setId(topic.getId());
                response.setTopicName(topic.getTopicName());
                response.setCategory(topic.getCategory());
                response.setDifficulty(topic.getDifficulty());
                response.setSolved(topic.isSolved());
                response.setSolvedDate(topic.getSolvedDate());
                response.setNextRevisionDate(topic.getNextRevisionDate());
                response.setRevisionIntervalDays(topic.getRevisionIntervalDays());

                boolean needsRevision = topic.isSolved() && topic.getNextRevisionDate() != null
                                && !topic.getNextRevisionDate().isAfter(LocalDate.now());
                response.setNeedsRevision(needsRevision);

                response.setPlatform(topic.getPlatform());
                response.setProblemUrl(topic.getProblemUrl());
                response.setNotes(topic.getNotes());
                response.setPracticeCount(topic.getPracticeCount());
                return response;
        }
}
