package com.example.demo.dto;

import com.example.demo.model.DsaCategory;
import com.example.demo.model.DsaDifficulty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.time.LocalDate;

@Data
public class DsaTopicRequest {

    @NotBlank
    @Size(max = 150)
    private String topicName;

    @NotNull
    private DsaCategory category;

    @NotNull
    private DsaDifficulty difficulty;

    private boolean solved;
    private LocalDate solvedDate;
    private LocalDate nextRevisionDate;

    @Min(1)
    @Max(365)
    private Integer revisionIntervalDays;

    @Size(max = 30)
    private String platform;

    @Size(max = 500)
    private String problemUrl;

    @Size(max = 4000)
    private String notes;

    @Min(0)
    @Max(10000)
    private int practiceCount;
}
