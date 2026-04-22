package com.example.Yuhbaek.dto.diagnosis;

import lombok.*;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiagnosisHistoryItemResponse {

    private Long reviewId;
    private String bookTitle;

    private Integer emotionScore;
    private Integer analysisScore;
    private Integer criticismScore;
    private Integer empathyScore;
    private Integer creativityScore;

    private LocalDateTime createdAt;
}