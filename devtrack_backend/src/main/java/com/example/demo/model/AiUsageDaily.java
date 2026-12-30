package com.example.demo.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(name = "ai_usage_daily", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ai_usage_daily_user_date", columnNames = {"user_id", "usage_date"})
})
@Data
@NoArgsConstructor
public class AiUsageDaily {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "usage_date", nullable = false)
    private LocalDate usageDate;

    @Column(name = "request_count", nullable = false)
    private int requestCount = 0;

    public AiUsageDaily(User user, LocalDate usageDate, int requestCount) {
        this.user = user;
        this.usageDate = usageDate;
        this.requestCount = requestCount;
    }
}
