package com.example.Yuhbaek.dto.recommend;

import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecommendationResponse {

    private RecommendedBookItemResponse preferenceBook;
    private RecommendedBookItemResponse growthBook;
}