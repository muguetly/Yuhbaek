package com.example.Yuhbaek.entity.thinking;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "user_strategy_weight",
        uniqueConstraints = @UniqueConstraint(
                columnNames = {"user_id", "thinking_type"}))
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserStrategyWeight {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "thinking_type", nullable = false)
    private ThinkingType thinkingType;

    @Column(name = "weight", nullable = false)
    private Double weight;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public void update(double delta) {
        this.weight = Math.max(0.1, Math.min(3.0, this.weight + delta));
        this.updatedAt = LocalDateTime.now();
    }
}