package com.example.Yuhbaek.controller.diagnosis;

import com.example.Yuhbaek.dto.diagnosis.DiagnosisCompleteResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisHistoryItemResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisLatestResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisRadarResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisTrendResponse;
import com.example.Yuhbaek.service.diagnosis.FinalDiagnosisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/diagnosis")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "최종 자가진단 API", description = "채팅 종료 후 최종 자가진단 생성 및 조회")
public class DiagnosisController {

    private final FinalDiagnosisService finalDiagnosisService;

    @Operation(summary = "채팅 종료 및 최종 자가진단 생성")
    @PostMapping("/rooms/{roomId}/complete")
    public ResponseEntity<?> completeDiagnosis(
            @Parameter(description = "채팅방 ID", required = true)
            @PathVariable Long roomId) {
        try {
            DiagnosisCompleteResponse response = finalDiagnosisService.completeDiagnosis(roomId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("message", "채팅이 종료되고 최종 자가진단이 생성되었습니다.");
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("최종 자가진단 생성 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("최종 자가진단 생성 실패", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "최종 자가진단 생성 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    @Operation(summary = "최신 자가진단 조회")
    @GetMapping("/users/{userId}/latest")
    public ResponseEntity<?> getLatestDiagnosis(
            @Parameter(description = "사용자 ID", required = true)
            @PathVariable Long userId) {
        try {
            DiagnosisLatestResponse response = finalDiagnosisService.getLatestDiagnosis(userId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("최신 자가진단 조회 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("최신 자가진단 조회 실패", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "최신 자가진단 조회 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    @Operation(summary = "최근 책별 자가진단 이력 조회")
    @GetMapping("/users/{userId}/history")
    public ResponseEntity<?> getHistory(
            @Parameter(description = "사용자 ID", required = true)
            @PathVariable Long userId) {
        try {
            List<DiagnosisHistoryItemResponse> responses = finalDiagnosisService.getHistory(userId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("data", responses);

            return ResponseEntity.ok(result);

        } catch (Exception e) {
            log.error("자가진단 이력 조회 실패", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "자가진단 이력 조회 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    @Operation(summary = "오각형 그래프용 최신 자가진단 조회")
    @GetMapping("/users/{userId}/radar")
    public ResponseEntity<?> getRadarDiagnosis(
            @Parameter(description = "사용자 ID", required = true)
            @PathVariable Long userId) {
        try {
            DiagnosisRadarResponse response = finalDiagnosisService.getRadarDiagnosis(userId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("오각형 그래프 데이터 조회 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("오각형 그래프 데이터 조회 실패", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "오각형 그래프 데이터 조회 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    @Operation(summary = "책별 사고스타일 변화 그래프용 데이터 조회")
    @GetMapping("/users/{userId}/trend")
    public ResponseEntity<?> getTrend(
            @Parameter(description = "사용자 ID", required = true)
            @PathVariable Long userId) {
        try {
            DiagnosisTrendResponse response = finalDiagnosisService.getTrend(userId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("책별 변화 그래프 데이터 조회 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("책별 변화 그래프 데이터 조회 실패", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "책별 변화 그래프 데이터 조회 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }
}