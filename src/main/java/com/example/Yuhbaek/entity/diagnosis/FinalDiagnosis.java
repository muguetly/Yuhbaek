package com.example.Yuhbaek.entity.diagnosis;

import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.entity.topic.TopicRole;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "final_diagnosis")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FinalDiagnosis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "diagnosis_id")
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "review_id", nullable = false, unique = true)
    private Long reviewId;

    @Column(name = "room_id", nullable = false, unique = true)
    private Long roomId;

    @Column(name = "selected_topic_id", nullable = false)
    private Long selectedTopicId;

    @Enumerated(EnumType.STRING)
    @Column(name = "selected_topic_role", nullable = false)
    private TopicRole selectedTopicRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "selected_thinking_type", nullable = false)
    private ThinkingType selectedThinkingType;

    @Column(name = "initial_emotion_score", nullable = false)
    private Integer initialEmotionScore;

    @Column(name = "initial_analysis_score", nullable = false)
    private Integer initialAnalysisScore;

    @Column(name = "initial_criticism_score", nullable = false)
    private Integer initialCriticismScore;

    @Column(name = "initial_empathy_score", nullable = false)
    private Integer initialEmpathyScore;

    @Column(name = "initial_creativity_score", nullable = false)
    private Integer initialCreativityScore;

    @Column(name = "final_emotion_score", nullable = false)
    private Integer finalEmotionScore;

    @Column(name = "final_analysis_score", nullable = false)
    private Integer finalAnalysisScore;

    @Column(name = "final_criticism_score", nullable = false)
    private Integer finalCriticismScore;

    @Column(name = "final_empathy_score", nullable = false)
    private Integer finalEmpathyScore;

    @Column(name = "final_creativity_score", nullable = false)
    private Integer finalCreativityScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "top_type", nullable = false)
    private ThinkingType topType;

    @Enumerated(EnumType.STRING)
    @Column(name = "middle_type", nullable = false)
    private ThinkingType middleType;

    @Enumerated(EnumType.STRING)
    @Column(name = "growth_type", nullable = false)
    private ThinkingType growthType;

    @Column(name = "summary_comment", columnDefinition = "TEXT")
    private String summaryComment;

    // 추가된 필드
    @Column(name = "conversation_summary_json", columnDefinition = "TEXT")
    private String conversationSummaryJson;

    @Column(name = "hashtags_json", columnDefinition = "TEXT")
    private String hashtagsJson;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}