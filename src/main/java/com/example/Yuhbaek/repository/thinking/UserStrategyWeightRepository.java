package com.example.Yuhbaek.repository.thinking;

import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.entity.thinking.UserStrategyWeight;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserStrategyWeightRepository
        extends JpaRepository<UserStrategyWeight, Long> {

    List<UserStrategyWeight> findByUserId(Long userId);

    Optional<UserStrategyWeight> findByUserIdAndThinkingType(
            Long userId, ThinkingType thinkingType);
}