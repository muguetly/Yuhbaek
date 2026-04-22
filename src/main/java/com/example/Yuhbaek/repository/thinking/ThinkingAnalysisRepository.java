package com.example.Yuhbaek.repository.thinking;

import com.example.Yuhbaek.entity.thinking.ThinkingAnalysis;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ThinkingAnalysisRepository extends JpaRepository<ThinkingAnalysis, Long> {

    Optional<ThinkingAnalysis> findByReviewId(Long reviewId);

    boolean existsByReviewId(Long reviewId);
}