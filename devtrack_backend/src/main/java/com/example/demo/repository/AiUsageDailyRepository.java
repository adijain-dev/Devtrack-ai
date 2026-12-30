package com.example.demo.repository;

import com.example.demo.model.AiUsageDaily;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface AiUsageDailyRepository extends JpaRepository<AiUsageDaily, Long> {
    Optional<AiUsageDaily> findByUserIdAndUsageDate(Long userId, LocalDate usageDate);

    @Modifying
    @Query("UPDATE AiUsageDaily a SET a.requestCount = a.requestCount + 1 " +
            "WHERE a.user.id = :userId AND a.usageDate = :usageDate AND a.requestCount < :limit")
    int tryIncrementUsage(
            @Param("userId") Long userId,
            @Param("usageDate") LocalDate usageDate,
            @Param("limit") int limit);

    @Modifying
    @Query("UPDATE AiUsageDaily a SET a.requestCount = a.requestCount - 1 " +
            "WHERE a.user.id = :userId AND a.usageDate = :usageDate AND a.requestCount > 0")
    int decrementUsage(
            @Param("userId") Long userId,
            @Param("usageDate") LocalDate usageDate);
}
