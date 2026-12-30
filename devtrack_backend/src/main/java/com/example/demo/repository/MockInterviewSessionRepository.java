package com.example.demo.repository;

import com.example.demo.model.MockInterviewSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MockInterviewSessionRepository extends JpaRepository<MockInterviewSession, Long> {
    Page<MockInterviewSession> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<MockInterviewSession> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = "rounds")
    Optional<MockInterviewSession> findWithRoundsByIdAndUserId(Long id, Long userId);
}
