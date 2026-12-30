package com.example.demo.controller;

import com.example.demo.dto.InternshipRequest;
import com.example.demo.dto.InternshipResponse;
import com.example.demo.dto.MessageResponse;
import com.example.demo.dto.PagedResponse;
import com.example.demo.security.UserDetailsImpl;
import com.example.demo.service.InternshipService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/internships")
public class InternshipController {

    private static final int MAX_PAGE_SIZE = 100;

    @Autowired
    private InternshipService internshipService;

    @GetMapping
    public ResponseEntity<PagedResponse<InternshipResponse>> getAllInternships(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(internshipService.getAllInternships(userDetails.getId(), safePage(page, size)));
    }

    @GetMapping("/upcoming-interviews")
    public ResponseEntity<PagedResponse<InternshipResponse>> getUpcomingInterviews(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(internshipService.getUpcomingInterviews(userDetails.getId(), safePage(page, size)));
    }

    @PostMapping
    public ResponseEntity<InternshipResponse> createInternship(
            @Valid @RequestBody InternshipRequest request,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(internshipService.createInternship(userDetails.getId(), request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<InternshipResponse> updateInternship(
            @PathVariable Long id,
            @Valid @RequestBody InternshipRequest request,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(internshipService.updateInternship(userDetails.getId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<MessageResponse> deleteInternship(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        internshipService.deleteInternship(userDetails.getId(), id);
        return ResponseEntity.ok(new MessageResponse("Internship deleted successfully."));
    }

    private Pageable safePage(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE));
    }
}
