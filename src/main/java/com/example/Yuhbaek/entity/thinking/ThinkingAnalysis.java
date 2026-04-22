package com.example.Yuhbaek.entity.thinking;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "thinking_analysis")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ThinkingAnalysis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "review_id", nullable = false, unique = true)
    private Long reviewId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "emotion_score", nullable = false)
    private Integer emotionScore;

    @Column(name = "analysis_score", nullable = false)
    private Integer analysisScore;

    @Column(name = "criticism_score", nullable = false)
    private Integer criticismScore;

    @Column(name = "empathy_score", nullable = false)
    private Integer empathyScore;

    @Column(name = "creativity_score", nullable = false)
    private Integer creativityScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "top_type", nullable = false)
    private ThinkingType topType;

    @Enumerated(EnumType.STRING)
    @Column(name = "middle_type", nullable = false)
    private ThinkingType middleType;

    @Enumerated(EnumType.STRING)
    @Column(name = "growth_type", nullable = false)
    private ThinkingType growthType;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public void updateScores(
            Integer emotionScore,
            Integer analysisScore,
            Integer criticismScore,
            Integer empathyScore,
            Integer creativityScore,
            ThinkingType topType,
            ThinkingType middleType,
            ThinkingType growthType
    ) {
        this.emotionScore = emotionScore;
        this.analysisScore = analysisScore;
        this.criticismScore = criticismScore;
        this.empathyScore = empathyScore;
        this.creativityScore = creativityScore;
        this.topType = topType;
        this.middleType = middleType;
        this.growthType = growthType;
    }
}