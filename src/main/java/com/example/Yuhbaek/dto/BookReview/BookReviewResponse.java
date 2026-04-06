package com.example.Yuhbaek.dto.BookReview;

import lombok.*;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookReviewResponse {

    private Long id;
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
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}