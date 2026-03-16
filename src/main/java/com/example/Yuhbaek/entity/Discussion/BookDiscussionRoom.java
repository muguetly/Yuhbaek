package com.example.Yuhbaek.entity.Discussion;

import com.example.Yuhbaek.entity.SignUp.UserEntity;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "book_discussion_rooms")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookDiscussionRoom {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 500)
    private String bookTitle;

    @Column(nullable = false, length = 500)
    private String bookAuthor;

    @Column(length = 100)
    private String bookIsbn;

    @Column(length = 1000)
    private String bookCover;

    @Column(length = 500)
    private String bookPublisher;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private Integer maxParticipants = 4;

    @Column(nullable = false)
    private Integer currentParticipants = 0;

    @Column(nullable = false)
    private LocalDateTime discussionStartTime;

    @Column(nullable = false)
    private Integer estimatedDurationMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DiscussionStatus status = DiscussionStatus.WAITING;

    @Column(columnDefinition = "JSON")
    private String discussionRules;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "host_id", nullable = false)
    private UserEntity host;

    @OneToMany(mappedBy = "discussionRoom", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<DiscussionParticipant> participants = new ArrayList<>();

    @OneToMany(mappedBy = "discussionRoom", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<DiscussionMessage> messages = new ArrayList<>();

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public enum DiscussionStatus {
        WAITING,
        IN_PROGRESS,
        FINISHED
    }

    public void setDiscussionRules(List<String> rules) {
        if (rules == null || rules.isEmpty()) {
            throw new IllegalArgumentException("대화 규칙은 최소 1개 이상 설정해야 합니다");
        }
        if (rules.size() > 4) {
            throw new IllegalArgumentException("대화 규칙은 최대 4개까지 설정 가능합니다");
        }
        try {
            ObjectMapper objectMapper = new ObjectMapper();
            this.discussionRules = objectMapper.writeValueAsString(rules);
        } catch (Exception e) {
            throw new RuntimeException("규칙 변환 중 오류 발생", e);
        }
    }

    public List<String> getDiscussionRulesList() {
        if (discussionRules == null || discussionRules.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            ObjectMapper objectMapper = new ObjectMapper();
            return objectMapper.readValue(discussionRules, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public void incrementParticipants() {
        this.currentParticipants++;
    }

    public void decrementParticipants() {
        if (this.currentParticipants > 0) {
            this.currentParticipants--;
        }
    }

    public boolean isFull() {
        return this.currentParticipants >= this.maxParticipants;
    }

    /**
     * 예약 시간이 지났는지 확인
     */
    public boolean isScheduledTimeReached() {
        return LocalDateTime.now().isAfter(this.discussionStartTime) ||
                LocalDateTime.now().isEqual(this.discussionStartTime);
    }

    /**
     * 시작 10분 전인지 확인
     */
    public boolean isWithinTenMinutesBeforeStart() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime tenMinutesBefore = this.discussionStartTime.minusMinutes(10);
        return !now.isBefore(tenMinutesBefore);
    }

    /**
     * 모든 참여자가 준비 완료했는지 확인
     */
    public boolean areAllParticipantsReady() {
        if (this.participants.isEmpty()) {
            return false;
        }

        long activeCount = this.participants.stream()
                .filter(DiscussionParticipant::getIsActive)
                .count();

        long readyCount = this.participants.stream()
                .filter(DiscussionParticipant::getIsActive)
                .filter(DiscussionParticipant::getIsReady)
                .count();

        return activeCount > 0 && activeCount == readyCount;
    }

    /**
     * 토론 시작 가능 여부 확인
     * 조건 1: 시작 10분 전 이내 AND 모든 활성 참여자 준비 완료
     * 조건 2: 시작 시간 도달 → 자동 시작
     */
    public boolean canStart() {
        return (isWithinTenMinutesBeforeStart() && areAllParticipantsReady())
                || isScheduledTimeReached();
    }

    /**
     * 토론방 상태 업데이트
     */
    public void updateStatus() {
        if (this.status == DiscussionStatus.FINISHED) {
            return;
        }

        if (canStart()) {
            this.status = DiscussionStatus.IN_PROGRESS;
        } else {
            this.status = DiscussionStatus.WAITING;
        }
    }

    /**
     * 강제 시작 (방장 권한)
     */
    public void forceStart() {
        this.status = DiscussionStatus.IN_PROGRESS;
    }

    /**
     * 토론방 종료
     */
    public void finish() {
        this.status = DiscussionStatus.FINISHED;
    }

    /**
     * 예상 종료 시간 계산
     */
    public LocalDateTime getEstimatedEndTime() {
        if (this.discussionStartTime == null || this.estimatedDurationMinutes == null) {
            return null;
        }
        return this.discussionStartTime.plusMinutes(this.estimatedDurationMinutes);
    }
}