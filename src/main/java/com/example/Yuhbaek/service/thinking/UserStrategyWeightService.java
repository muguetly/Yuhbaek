package com.example.Yuhbaek.service.thinking;

import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.entity.thinking.UserStrategyWeight;
import com.example.Yuhbaek.repository.thinking.UserStrategyWeightRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserStrategyWeightService {

    private final UserStrategyWeightRepository weightRepository;

    // 유저 최초 사용 시 가중치 1.0으로 초기화
    @Transactional
    public void initWeights(Long userId) {
        List<UserStrategyWeight> existing =
                weightRepository.findByUserId(userId);
        if (!existing.isEmpty()) return;

        for (ThinkingType type : ThinkingType.values()) {
            weightRepository.save(UserStrategyWeight.builder()
                    .userId(userId)
                    .thinkingType(type)
                    .weight(1.0)
                    .updatedAt(LocalDateTime.now())
                    .build());
        }
        log.info("가중치 초기화 완료 - userId: {}", userId);
    }

    // 채팅 결과로 가중치 업데이트
    @Transactional
    public void updateWeights(Long userId,
                              Map<ThinkingType, Integer> chatScores) {
        for (ThinkingType type : ThinkingType.values()) {
            int score = chatScores.getOrDefault(type, 0);
            double delta = score > 40 ? +0.1 : -0.05;

            UserStrategyWeight weight = weightRepository
                    .findByUserIdAndThinkingType(userId, type)
                    .orElseGet(() -> UserStrategyWeight.builder()
                            .userId(userId)
                            .thinkingType(type)
                            .weight(1.0)
                            .updatedAt(LocalDateTime.now())
                            .build());

            weight.update(delta);
            weightRepository.save(weight);

            log.info("가중치 업데이트 - userId: {}, type: {}, " +
                            "delta: {}, newWeight: {}",
                    userId, type, delta, weight.getWeight());
        }
    }

    // 가중치 가장 높은 유형 → TOP 발제문
    public ThinkingType getHighestWeightType(Long userId) {
        List<UserStrategyWeight> weights =
                weightRepository.findByUserId(userId);
        if (weights.isEmpty()) return null;

        return weights.stream()
                .max(Comparator.comparingDouble(UserStrategyWeight::getWeight))
                .map(UserStrategyWeight::getThinkingType)
                .orElse(null);
    }

    // 가중치 가장 낮은 유형 → GROWTH 발제문
    public ThinkingType getLowestWeightType(Long userId) {
        List<UserStrategyWeight> weights =
                weightRepository.findByUserId(userId);
        if (weights.isEmpty()) return null;

        return weights.stream()
                .min(Comparator.comparingDouble(UserStrategyWeight::getWeight))
                .map(UserStrategyWeight::getThinkingType)
                .orElse(null);
    }
}