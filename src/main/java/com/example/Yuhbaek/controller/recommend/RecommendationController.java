package com.example.Yuhbaek.controller.recommend;

import com.example.Yuhbaek.common.ApiResponse;
import com.example.Yuhbaek.dto.recommend.RecommendationResponse;
import com.example.Yuhbaek.service.recommend.RecommendationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/recommend")
@RequiredArgsConstructor
@Slf4j
public class RecommendationController {

    private final RecommendationService recommendationService;

    @GetMapping("/users/{userId}")
    public ResponseEntity<?> recommend(@PathVariable Long userId) {
        try {
            RecommendationResponse response = recommendationService.recommend(userId);
            return ResponseEntity.ok(ApiResponse.ok(response));
        } catch (IllegalArgumentException e) {
            log.error("추천 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("추천 실패", e);
            return ResponseEntity.status(500).body(ApiResponse.fail("추천 중 오류가 발생했습니다."));
        }
    }
}