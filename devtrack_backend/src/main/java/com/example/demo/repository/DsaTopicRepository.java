package com.example.demo.repository;

import com.example.demo.model.DsaTopic;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface DsaTopicRepository extends JpaRepository<DsaTopic, Long> {
    Page<DsaTopic> findByUserId(Long userId, Pageable pageable);

    List<DsaTopic> findByUserId(Long userId);

    Optional<DsaTopic> findByIdAndUserId(Long id, Long userId);

    Page<DsaTopic> findByUserIdAndSolvedTrueAndNextRevisionDateLessThanEqualOrderByNextRevisionDateAsc(
            Long userId, LocalDate date, Pageable pageable);

    Optional<DsaTopic> findByUserIdAndTopicNameIgnoreCase(Long userId, String topicName);
}
