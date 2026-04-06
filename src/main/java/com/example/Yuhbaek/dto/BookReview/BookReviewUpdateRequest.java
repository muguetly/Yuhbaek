package com.example.Yuhbaek.dto.BookReview;

import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookReviewUpdateRequest {

    private String content;
    private Integer rating;
}