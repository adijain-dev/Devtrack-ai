package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AiRequest {

    @NotBlank
    @Size(max = 150)
    private String role; // e.g. "SDE Intern at Google"

    @NotBlank
    @Size(max = 4000)
    private String experience; // e.g. "Worked on REST APIs and React dashboards"

    @Size(max = 2000)
    private String additionalContext; // optional extra context
}
