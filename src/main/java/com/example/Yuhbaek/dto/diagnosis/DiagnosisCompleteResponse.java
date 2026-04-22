package com.example.Yuhbaek.dto.diagnosis;

import com.example.Yuhbaek.entity.thinking.ThinkingType;
import lombok.*;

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

    private Integer finalEmotionScore;
    private Integer finalAnalysisScore;
    private Integer finalCriticismScore;
    private Integer finalEmpathyScore;
    private Integer finalCreativityScore;

    private ThinkingType topType;
    private ThinkingType middleType;
    private ThinkingType growthType;

    private String summaryComment;
}