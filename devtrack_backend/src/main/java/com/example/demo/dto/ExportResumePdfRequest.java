package com.example.demo.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExportResumePdfRequest {
    @Size(max = 100)
    private String candidateName;

    @Email
    @Size(max = 100)
    private String candidateEmail;

    @NotBlank
    @Size(max = 150)
    private String role;

    @Size(max = 4000)
    private String experience;

    @NotBlank
    @Size(max = 10000)
    private String bullets;
}
