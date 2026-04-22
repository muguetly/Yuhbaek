package com.example.Yuhbaek.dto.diagnosis;

import com.example.Yuhbaek.entity.thinking.ThinkingType;
import lombok.*;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiagnosisRadarResponse {

    private List<String> labels;
    private List<Integer> scores;

    private ThinkingType topType;
    private ThinkingType middleType;
    private ThinkingType growthType;

    private String summaryComment;
}