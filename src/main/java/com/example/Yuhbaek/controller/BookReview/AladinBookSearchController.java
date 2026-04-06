package com.example.Yuhbaek.controller.BookReview;

import com.example.Yuhbaek.dto.BookReview.AladinBookSearchResponse;
import com.example.Yuhbaek.service.BookReview.AladinBookSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/aladin/books")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "알라딘 책 검색 API", description = "알라딘 API를 이용한 책 검색")
public class AladinBookSearchController {

    private final AladinBookSearchService aladinBookSearchService;

    @Operation(summary = "알라딘 책 검색", description = "알라딘 API로 책을 검색합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "검색 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 요청"),
            @ApiResponse(responseCode = "500", description = "서버 오류")
    })
    @GetMapping("/search")
    public ResponseEntity<?> searchBooks(
            @Parameter(description = "검색어", required = true)
            @RequestParam String query) {
        try {
            AladinBookSearchResponse response = aladinBookSearchService.searchBooks(query);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("알라딘 책 검색 실패 (잘못된 요청): {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("알라딘 책 검색 실패: {}", e.getMessage(), e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "책 검색 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }
}