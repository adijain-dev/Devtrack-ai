package com.example.demo.controller;

import com.example.demo.dto.CodingProfileStatsDto;
import com.example.demo.dto.DsaTopicRequest;
import com.example.demo.dto.DsaTopicResponse;
import com.example.demo.dto.MessageResponse;
import com.example.demo.dto.PagedResponse;
import com.example.demo.dto.SyncProfileRequest;
import com.example.demo.security.UserDetailsImpl;
import com.example.demo.service.CodingProfileSyncService;
import com.example.demo.service.DsaTopicService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dsa")
public class DsaTopicController {

    private static final int MAX_PAGE_SIZE = 100;

    @Autowired
    private DsaTopicService dsaTopicService;

    @Autowired
    private CodingProfileSyncService codingProfileSyncService;

    @GetMapping
    public ResponseEntity<PagedResponse<DsaTopicResponse>> getAllTopics(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(dsaTopicService.getAllTopics(userDetails.getId(), safePage(page, size)));
    }

    @GetMapping("/revisions")
    public ResponseEntity<PagedResponse<DsaTopicResponse>> getTopicsDueForRevision(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(dsaTopicService.getTopicsDueForRevision(userDetails.getId(), safePage(page, size)));
    }

    @PostMapping("/{id}/review")
    public ResponseEntity<DsaTopicResponse> reviewTopic(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(dsaTopicService.reviewTopic(userDetails.getId(), id));
    }

    @PostMapping("/sync")
    public ResponseEntity<CodingProfileStatsDto> syncProfile(
            @Valid @RequestBody SyncProfileRequest request,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(codingProfileSyncService.syncProfile(userDetails.getId(), request));
    }

    @PostMapping
    public ResponseEntity<DsaTopicResponse> createTopic(
            @Valid @RequestBody DsaTopicRequest request,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(dsaTopicService.createTopic(userDetails.getId(), request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<DsaTopicResponse> updateTopic(
            @PathVariable Long id,
            @Valid @RequestBody DsaTopicRequest request,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        return ResponseEntity.ok(dsaTopicService.updateTopic(userDetails.getId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<MessageResponse> deleteTopic(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetailsImpl userDetails) {
        dsaTopicService.deleteTopic(userDetails.getId(), id);
        return ResponseEntity.ok(new MessageResponse("DSA topic deleted successfully."));
    }

    private Pageable safePage(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE));
    }
}
