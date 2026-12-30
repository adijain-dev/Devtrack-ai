package com.example.demo.repository;

import com.example.demo.model.Internship;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InternshipRepository extends JpaRepository<Internship, Long> {
    Page<Internship> findByUserId(Long userId, Pageable pageable);

    List<Internship> findByUserId(Long userId);

    Optional<Internship> findByIdAndUserId(Long id, Long userId);

    Page<Internship> findByUserIdAndInterviewDateIsNotNullOrderByInterviewDateAsc(Long userId, Pageable pageable);
}
