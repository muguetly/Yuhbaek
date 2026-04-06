package com.example.Yuhbaek.dto.BookReview;

import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookReviewCreateRequest {

    private Long userId;

    private String bookTitle;
    private String bookAuthor;
    private String bookPublisher;
    private String bookCover;
    private String bookIsbn;
    private String bookCategory;
    private String bookDescription;

    private String content;
    private Integer rating;
}