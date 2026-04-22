package com.example.Yuhbaek.service.recommend;

import com.example.Yuhbaek.dto.BookReview.AladinBookSearchResponse;
import com.example.Yuhbaek.dto.recommend.RecommendationResponse;
import com.example.Yuhbaek.dto.recommend.RecommendedBookItemResponse;
import com.example.Yuhbaek.entity.diagnosis.FinalDiagnosis;
import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.repository.diagnosis.FinalDiagnosisRepository;
import com.example.Yuhbaek.service.BookReview.AladinBookSearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class RecommendationService {

    private final FinalDiagnosisRepository finalDiagnosisRepository;
    private final AladinBookSearchService aladinBookSearchService;

    public RecommendationResponse recommend(Long userId) {

        List<FinalDiagnosis> recentList = finalDiagnosisRepository
                .findByUserIdOrderByCreatedAtDesc(userId);

        if (recentList.isEmpty()) {
            throw new IllegalArgumentException("자가진단 결과가 없습니다.");
        }

        ThinkingType preferenceType = findPersistentHighType(recentList);
        ThinkingType growthType = findPersistentLowType(recentList);

        log.info("추천 계산 - userId: {}, preferenceType: {}, growthType: {}",
                userId, preferenceType, growthType);

        String preferenceQuery = buildQuery(preferenceType);
        AladinBookSearchResponse preferenceResult =
                aladinBookSearchService.searchBooks(preferenceQuery);
        RecommendedBookItemResponse preferenceBook =
                buildBook(preferenceResult, preferenceType, true);

        String growthQuery = buildQuery(growthType);
        AladinBookSearchResponse growthResult =
                aladinBookSearchService.searchBooks(growthQuery);
        RecommendedBookItemResponse growthBook =
                buildBook(growthResult, growthType, false);

        return RecommendationResponse.builder()
                .preferenceBook(preferenceBook)
                .growthBook(growthBook)
                .build();
    }

    private Map<ThinkingType, Double> calculateWeightedScores(
            List<FinalDiagnosis> diagnoses) {

        Map<ThinkingType, Double> weightedScores = new EnumMap<>(ThinkingType.class);
        for (ThinkingType type : ThinkingType.values()) {
            weightedScores.put(type, 0.0);
        }

        double totalWeight = 0;
        for (int i = 0; i < diagnoses.size(); i++) {
            FinalDiagnosis d = diagnoses.get(i);
            double weight = 1.0 / (i + 1);

            weightedScores.merge(ThinkingType.EMOTION,
                    d.getFinalEmotionScore() * weight, Double::sum);
            weightedScores.merge(ThinkingType.ANALYSIS,
                    d.getFinalAnalysisScore() * weight, Double::sum);
            weightedScores.merge(ThinkingType.CRITICISM,
                    d.getFinalCriticismScore() * weight, Double::sum);
            weightedScores.merge(ThinkingType.EMPATHY,
                    d.getFinalEmpathyScore() * weight, Double::sum);
            weightedScores.merge(ThinkingType.CREATIVITY,
                    d.getFinalCreativityScore() * weight, Double::sum);

            totalWeight += weight;
        }

        double finalTotal = totalWeight;
        weightedScores.replaceAll((type, score) -> score / finalTotal);

        log.info("가중 이동 평균 계산 완료: {}", weightedScores);
        return weightedScores;
    }

    private ThinkingType findPersistentHighType(List<FinalDiagnosis> diagnoses) {
        return calculateWeightedScores(diagnoses).entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(diagnoses.get(0).getTopType());
    }

    private ThinkingType findPersistentLowType(List<FinalDiagnosis> diagnoses) {
        return calculateWeightedScores(diagnoses).entrySet().stream()
                .min(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(diagnoses.get(0).getGrowthType());
    }

    private String buildQuery(ThinkingType type) {
        return switch (type) {
            case EMOTION -> "감성 소설 위로";
            case ANALYSIS -> "논리 사고 인문 과학";
            case CRITICISM -> "사회 비판 소설";
            case EMPATHY -> "인물 감정 성장 소설";
            case CREATIVITY -> "상상력 SF 판타지";
        };
    }

    private RecommendedBookItemResponse buildBook(
            AladinBookSearchResponse response,
            ThinkingType type,
            boolean isPreference) {

        if (response.getBooks().isEmpty()) {
            throw new IllegalArgumentException("추천 결과가 없습니다.");
        }

        AladinBookSearchResponse.BookItem book = response.getBooks().get(0);

        return RecommendedBookItemResponse.builder()
                .title(book.getTitle())
                .author(book.getAuthor())
                .publisher(book.getPublisher())
                .cover(book.getCover())
                .description(book.getDescription())
                .reason(buildReason(type, isPreference))
                .build();
    }

    private String buildReason(ThinkingType type, boolean isPreference) {
        String typeKorean = switch (type) {
            case EMOTION -> "감정형";
            case ANALYSIS -> "분석형";
            case CRITICISM -> "비평형";
            case EMPATHY -> "공감형";
            case CREATIVITY -> "창의형";
        };

        if (isPreference) {
            return typeKorean + " 사고가 전체 독서 이력에서 "
                    + "지속적으로 높게 나타났습니다. "
                    + "이와 잘 맞는 책을 추천합니다.";
        } else {
            return typeKorean + " 사고가 전체 독서 이력에서 "
                    + "지속적으로 낮게 나타났습니다. "
                    + "이를 성장시키기 위한 책을 추천합니다.";
        }
    }
}