package com.example.Yuhbaek.dto.recommend;

import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecommendedBookItemResponse {

    private String isbn;

    private String title;
    private String author;
    private String publisher;
    private String cover;
    private String description;

    private String reason;
}