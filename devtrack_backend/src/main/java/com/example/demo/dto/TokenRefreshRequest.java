package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TokenRefreshRequest {
    @NotBlank
    @Size(max = 256)
    private String refreshToken;
}
