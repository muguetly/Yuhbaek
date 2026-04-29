package com.example.Yuhbaek.dto.BookReview;

import lombok.*;
import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AladinBookSearchResponse {

    private int totalResults;
    private List<BookItem> books;

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BookItem {
        private String isbn;
        private String title;
        private String author;
        private String publisher;
        private String cover;
        private String isbn13;
        private String categoryName;
        private String description;
    }
}