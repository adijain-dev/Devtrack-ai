package com.example.demo.dto;

import com.example.demo.model.ApplicationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.time.LocalDate;

@Data
public class InternshipRequest {

    @NotBlank
    @Size(max = 150)
    private String companyName;

    @NotBlank
    @Size(max = 150)
    private String role;

    @Size(max = 150)
    private String location;

    @Size(max = 100)
    private String salary;

    @Size(max = 500)
    private String jobLink;

    private ApplicationStatus status;
    private LocalDate appliedDate;
    private java.time.LocalDateTime interviewDate;
    private Boolean reminderEnabled;

    @Size(max = 500)
    private String resumeUrl;

    @Size(max = 200)
    private String resumeFileName;

    @Size(max = 4000)
    private String notes;
}
