package com.example.Yuhbaek.controller.diagnosis;

import com.example.Yuhbaek.common.ApiResponse;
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

import java.util.List;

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
            return ResponseEntity.ok(ApiResponse.ok("채팅이 종료되고 최종 자가진단이 생성되었습니다.", response));
        } catch (IllegalArgumentException e) {
            log.error("최종 자가진단 생성 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("최종 자가진단 생성 실패", e);
            return ResponseEntity.status(500).body(ApiResponse.fail("최종 자가진단 생성 중 오류가 발생했습니다."));
        }
    }

    @Operation(summary = "최신 자가진단 조회")
    @GetMapping("/users/{userId}/latest")
    public ResponseEntity<?> getLatestDiagnosis(
            @Parameter(description = "사용자 ID", required = true)
            @PathVariable Long userId) {
        try {
            DiagnosisLatestResponse response = finalDiagnosisService.getLatestDiagnosis(userId);
            return ResponseEntity.ok(ApiResponse.ok(response));
        } catch (IllegalArgumentException e) {
            log.error("최신 자가진단 조회 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("최신 자가진단 조회 실패", e);
            return ResponseEntity.status(500).body(ApiResponse.fail("최신 자가진단 조회 중 오류가 발생했습니다."));
        }
    }

    @Operation(summary = "최근 책별 자가진단 이력 조회")
    @GetMapping("/users/{userId}/history")
    public ResponseEntity<?> getHistory(
            @Parameter(description = "사용자 ID", required = true)
            @PathVariable Long userId) {
        try {
            List<DiagnosisHistoryItemResponse> responses = finalDiagnosisService.getHistory(userId);
            return ResponseEntity.ok(ApiResponse.ok(responses));
        } catch (Exception e) {
            log.error("자가진단 이력 조회 실패", e);
            return ResponseEntity.status(500).body(ApiResponse.fail("자가진단 이력 조회 중 오류가 발생했습니다."));
        }
    }

    @Operation(summary = "오각형 그래프용 최신 자가진단 조회")
    @GetMapping("/users/{userId}/radar")
    public ResponseEntity<?> getRadarDiagnosis(
            @Parameter(description = "사용자 ID", required = true)
            @PathVariable Long userId) {
        try {
            DiagnosisRadarResponse response = finalDiagnosisService.getRadarDiagnosis(userId);
            return ResponseEntity.ok(ApiResponse.ok(response));
        } catch (IllegalArgumentException e) {
            log.error("오각형 그래프 데이터 조회 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("오각형 그래프 데이터 조회 실패", e);
            return ResponseEntity.status(500).body(ApiResponse.fail("오각형 그래프 데이터 조회 중 오류가 발생했습니다."));
        }
    }

    @Operation(summary = "책별 사고스타일 변화 그래프용 데이터 조회")
    @GetMapping("/users/{userId}/trend")
    public ResponseEntity<?> getTrend(
            @Parameter(description = "사용자 ID", required = true)
            @PathVariable Long userId) {
        try {
            DiagnosisTrendResponse response = finalDiagnosisService.getTrend(userId);
            return ResponseEntity.ok(ApiResponse.ok(response));
        } catch (IllegalArgumentException e) {
            log.error("책별 변화 그래프 데이터 조회 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("책별 변화 그래프 데이터 조회 실패", e);
            return ResponseEntity.status(500).body(ApiResponse.fail("책별 변화 그래프 데이터 조회 중 오류가 발생했습니다."));
        }
    }
}