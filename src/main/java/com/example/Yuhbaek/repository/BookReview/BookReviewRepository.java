package com.example.Yuhbaek.repository.BookReview;

import com.example.Yuhbaek.entity.BookReview.BookReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookReviewRepository extends JpaRepository<BookReview, Long> {

    List<BookReview> findByUserIdOrderByCreatedAtDesc(Long userId);

    // 같은 유저 + 같은 ISBN 중복 체크
    boolean existsByUserIdAndBookIsbn(Long userId, String bookIsbn);
}