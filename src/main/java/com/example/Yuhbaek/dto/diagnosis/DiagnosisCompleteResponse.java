package com.example.Yuhbaek.dto.diagnosis;

import com.example.Yuhbaek.entity.thinking.ThinkingType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiagnosisCompleteResponse {

    private Long reviewId;
    private Long roomId;

    private Integer initialEmotionScore;
    private Integer initialAnalysisScore;
    private Integer initialCriticismScore;
    private Integer initialEmpathyScore;
    private Integer initialCreativityScore;

    private Integer emotionScore;
    private Integer analysisScore;
    private Integer criticismScore;
    private Integer empathyScore;
    private Integer creativityScore;

    private ThinkingType topType;
    private ThinkingType middleType;
    private ThinkingType growthType;

    private String summaryComment;

    private List<String> conversationSummary;
    private List<String> hashtags;
}