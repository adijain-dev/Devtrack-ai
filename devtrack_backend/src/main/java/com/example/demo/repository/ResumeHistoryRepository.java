package com.example.demo.repository;

import com.example.demo.model.ResumeHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ResumeHistoryRepository extends JpaRepository<ResumeHistory, Long> {
    Page<ResumeHistory> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<ResumeHistory> findByIdAndUserId(Long id, Long userId);
}
