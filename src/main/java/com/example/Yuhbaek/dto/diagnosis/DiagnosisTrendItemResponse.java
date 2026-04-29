package com.example.Yuhbaek.dto.diagnosis;

import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiagnosisTrendItemResponse {

    private Long reviewId;
    private String bookTitle;

    private Integer emotionScore;
    private Integer analysisScore;
    private Integer criticismScore;
    private Integer empathyScore;
    private Integer creativityScore;

    private Integer emotionChange;
    private Integer analysisChange;
    private Integer criticismChange;
    private Integer empathyChange;
    private Integer creativityChange;

    private String emotionInsight;
    private String analysisInsight;
    private String criticismInsight;
    private String empathyInsight;
    private String creativityInsight;
}