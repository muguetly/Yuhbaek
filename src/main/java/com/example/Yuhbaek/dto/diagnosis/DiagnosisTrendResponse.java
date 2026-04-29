package com.example.Yuhbaek.dto.diagnosis;

import lombok.*;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiagnosisTrendResponse {

    private List<DiagnosisTrendItemResponse> items;
    private DiagnosisTrendSummaryResponse summary;
}