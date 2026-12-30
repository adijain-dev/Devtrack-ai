package com.example.demo.service;

import com.example.demo.dto.InternshipRequest;
import com.example.demo.dto.InternshipResponse;
import com.example.demo.dto.PagedResponse;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.model.ApplicationStatus;
import com.example.demo.model.Internship;
import com.example.demo.model.Notification;
import com.example.demo.model.User;
import com.example.demo.repository.InternshipRepository;
import com.example.demo.repository.NotificationRepository;
import com.example.demo.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class InternshipService {

    @Autowired
    private InternshipRepository internshipRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Transactional(readOnly = true)
    public PagedResponse<InternshipResponse> getAllInternships(Long userId, Pageable pageable) {
        Page<InternshipResponse> page = internshipRepository.findByUserId(userId, pageable)
                .map(this::mapToResponse);
        return PagedResponse.from(page);
    }

    @Transactional
    public InternshipResponse createInternship(Long userId, InternshipRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        Internship internship = new Internship();
        internship.setUser(user);
        internship.setCompanyName(request.getCompanyName());
        internship.setRole(request.getRole());
        internship.setLocation(request.getLocation());
        internship.setSalary(request.getSalary());
        internship.setJobLink(request.getJobLink());
        if (request.getStatus() != null) {
            internship.setStatus(request.getStatus());
        }
        internship.setAppliedDate(request.getAppliedDate());
        internship.setInterviewDate(request.getInterviewDate());
        internship.setReminderEnabled(request.getReminderEnabled() != null
                ? request.getReminderEnabled()
                : (request.getInterviewDate() != null));
        internship.setResumeUrl(request.getResumeUrl());
        internship.setResumeFileName(request.getResumeFileName());
        internship.setNotes(request.getNotes());

        Internship saved = internshipRepository.save(internship);

        notificationRepository.save(new Notification(
                user,
                "Internship Added",
                String.format("Added application for %s at %s.", saved.getRole(), saved.getCompanyName())));

        if (saved.getInterviewDate() != null) {
            notificationRepository.save(new Notification(
                    user,
                    "Interview Reminder",
                    String.format("Interview scheduled with %s for %s on %s.",
                            saved.getCompanyName(), saved.getRole(),
                            saved.getInterviewDate().toString().replace("T", " at "))));
        }

        return mapToResponse(saved);
    }

    @Transactional
    public InternshipResponse updateInternship(Long userId, Long internshipId, InternshipRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        Internship internship = internshipRepository.findByIdAndUserId(internshipId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Internship not found."));

        ApplicationStatus oldStatus = internship.getStatus();
        LocalDateTime oldInterviewDate = internship.getInterviewDate();

        internship.setCompanyName(request.getCompanyName());
        internship.setRole(request.getRole());
        internship.setLocation(request.getLocation());
        internship.setSalary(request.getSalary());
        internship.setJobLink(request.getJobLink());
        if (request.getStatus() != null) {
            internship.setStatus(request.getStatus());
        }
        internship.setAppliedDate(request.getAppliedDate());
        internship.setInterviewDate(request.getInterviewDate());
        if (request.getReminderEnabled() != null) {
            internship.setReminderEnabled(request.getReminderEnabled());
        }
        internship.setResumeUrl(request.getResumeUrl());
        internship.setResumeFileName(request.getResumeFileName());
        internship.setNotes(request.getNotes());

        Internship updated = internshipRepository.save(internship);

        if (oldStatus != updated.getStatus()) {
            notificationRepository.save(new Notification(
                    user,
                    "Status Updated",
                    String.format("%s at %s status changed from %s to %s.",
                            updated.getRole(), updated.getCompanyName(), oldStatus, updated.getStatus())));
        }

        if (updated.getInterviewDate() != null && !updated.getInterviewDate().equals(oldInterviewDate)) {
            notificationRepository.save(new Notification(
                    user,
                    "Interview Scheduled",
                    String.format("Interview with %s for %s is set for %s.",
                            updated.getCompanyName(), updated.getRole(),
                            updated.getInterviewDate().toString().replace("T", " at "))));
        }

        return mapToResponse(updated);
    }

    @Transactional(readOnly = true)
    public PagedResponse<InternshipResponse> getUpcomingInterviews(Long userId, Pageable pageable) {
        Page<InternshipResponse> page = internshipRepository
                .findByUserIdAndInterviewDateIsNotNullOrderByInterviewDateAsc(userId, pageable)
                .map(this::mapToResponse);
        return PagedResponse.from(page);
    }

    @Transactional
    public void deleteInternship(Long userId, Long internshipId) {
        Internship internship = internshipRepository.findByIdAndUserId(internshipId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Internship not found."));
        internshipRepository.delete(internship);
    }

    private InternshipResponse mapToResponse(Internship internship) {
        InternshipResponse response = new InternshipResponse();
        response.setId(internship.getId());
        response.setCompanyName(internship.getCompanyName());
        response.setRole(internship.getRole());
        response.setLocation(internship.getLocation());
        response.setSalary(internship.getSalary());
        response.setJobLink(internship.getJobLink());
        response.setStatus(internship.getStatus());
        response.setAppliedDate(internship.getAppliedDate());
        response.setInterviewDate(internship.getInterviewDate());
        response.setReminderEnabled(internship.getReminderEnabled());
        response.setResumeUrl(internship.getResumeUrl());
        response.setResumeFileName(internship.getResumeFileName());
        response.setNotes(internship.getNotes());
        return response;
    }
}
