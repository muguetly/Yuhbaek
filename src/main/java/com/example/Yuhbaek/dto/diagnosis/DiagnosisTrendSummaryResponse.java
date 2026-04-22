package com.example.Yuhbaek.dto.diagnosis;

import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiagnosisTrendSummaryResponse {

    private String emotion;
    private String analysis;
    private String criticism;
    private String empathy;
    private String creativity;
}