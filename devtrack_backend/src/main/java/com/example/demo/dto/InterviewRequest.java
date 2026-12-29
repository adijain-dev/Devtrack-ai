package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class InterviewRequest {

    @NotBlank
    @Size(max = 150)
    private String topic; // e.g. "Arrays", "System Design", "Java OOP"

    @Size(max = 20)
    private String difficulty; // "Easy", "Medium", "Hard"

    @Size(max = 4000)
    private String previousQuestion; // the question that was just asked (for context)

    @Size(max = 8000)
    private String userAnswer; // the user's answer to evaluate (null when asking next question)

    private Long sessionId; // optional session ID to attach rounds to
}
