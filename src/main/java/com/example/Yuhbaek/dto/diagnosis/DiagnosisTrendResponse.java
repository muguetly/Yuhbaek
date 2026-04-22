package com.example.Yuhbaek.dto.diagnosis;

import lombok.*;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiagnosisTrendResponse {

    private List<String> books;

    private List<Integer> emotionScores;
    private List<Integer> analysisScores;
    private List<Integer> criticismScores;
    private List<Integer> empathyScores;
    private List<Integer> creativityScores;

    private DiagnosisTrendSummaryResponse summary;
}