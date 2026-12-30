package com.example.demo.service;

import com.example.demo.exception.TooManyRequestsException;
import com.example.demo.model.AiUsageDaily;
import com.example.demo.model.User;
import com.example.demo.repository.AiUsageDailyRepository;
import com.example.demo.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Service
public class AiQuotaService {

    @Value("${app.ai.daily-quota:25}")
    private int dailyQuota;

    @Autowired
    private AiUsageDailyRepository aiUsageDailyRepository;

    @Autowired
    private UserRepository userRepository;

    /**
     * Atomically reserves one daily AI request slot for the user (UTC day).
     * Throws 429 if the user has already reached their daily limit.
     */
    @Transactional
    public void reserveOrThrow(Long userId) {
        if (userId == null) {
            return;
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        int updated = aiUsageDailyRepository.tryIncrementUsage(userId, today, dailyQuota);
        if (updated == 1) {
            return;
        }

        if (aiUsageDailyRepository.findByUserIdAndUsageDate(userId, today).isPresent()) {
            throw new TooManyRequestsException(
                    "Daily AI limit reached (" + dailyQuota + "/" + dailyQuota + "). Your quota resets tomorrow at 00:00 UTC.");
        }

        User userRef = userRepository.getReferenceById(userId);
        try {
            aiUsageDailyRepository.saveAndFlush(new AiUsageDaily(userRef, today, 1));
        } catch (DataIntegrityViolationException race) {
            // Concurrent first request created the row; try atomic increment once more
            if (aiUsageDailyRepository.tryIncrementUsage(userId, today, dailyQuota) != 1) {
                throw new TooManyRequestsException(
                        "Daily AI limit reached (" + dailyQuota + "/" + dailyQuota + "). Your quota resets tomorrow at 00:00 UTC.");
            }
        }
    }

    /** Refunds one slot when the upstream AI provider fails so users aren't penalized for outages. */
    @Transactional
    public void refund(Long userId) {
        if (userId == null) {
            return;
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        aiUsageDailyRepository.decrementUsage(userId, today);
    }

    public int getDailyQuota() {
        return dailyQuota;
    }

    public int getUsedToday(Long userId) {
        if (userId == null) {
            return 0;
        }
        return aiUsageDailyRepository.findByUserIdAndUsageDate(userId, LocalDate.now(ZoneOffset.UTC))
                .map(AiUsageDaily::getRequestCount)
                .orElse(0);
    }
}
