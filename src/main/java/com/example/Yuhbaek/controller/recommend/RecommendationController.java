package com.example.Yuhbaek.controller.recommend;

import com.example.Yuhbaek.dto.recommend.RecommendationResponse;
import com.example.Yuhbaek.service.recommend.RecommendationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/recommend")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;

    @GetMapping("/users/{userId}")
    public ResponseEntity<?> recommend(@PathVariable Long userId) {

        RecommendationResponse response = recommendationService.recommend(userId);

        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("data", response);

        return ResponseEntity.ok(result);
    }
}