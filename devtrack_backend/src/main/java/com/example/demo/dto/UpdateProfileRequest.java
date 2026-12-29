package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class UpdateProfileRequest {
    @NotBlank
    @Size(min = 2, max = 50)
    private String name;

    @Size(max = 500)
    private String avatarUrl;
}
