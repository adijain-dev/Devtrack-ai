package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class SyncProfileRequest {
    @NotBlank
    @Size(max = 30)
    private String platform; // "LEETCODE" or "CODEFORCES"

    @NotBlank
    @Size(max = 64)
    private String username;

    private boolean importProblems = true;
}
