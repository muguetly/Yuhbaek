package com.example.Yuhbaek.service.thinking;

import com.example.Yuhbaek.dto.thinking.ThinkingAnalysisResponse;
import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.thinking.ThinkingAnalysis;
import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.repository.BookReview.BookReviewRepository;
import com.example.Yuhbaek.repository.thinking.ThinkingAnalysisRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ThinkingAnalysisService {

    private final BookReviewRepository bookReviewRepository;
    private final ThinkingAnalysisRepository thinkingAnalysisRepository;

    @Transactional
    public ThinkingAnalysisResponse analyzeReview(Long reviewId) {
        BookReview review = bookReviewRepository.findById(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("독후감을 찾을 수 없습니다. ID: " + reviewId));

        ScoreResult scoreResult = calculateScores(review.getContent());

        ThinkingAnalysis analysis = thinkingAnalysisRepository.findByReviewId(reviewId)
                .map(existing -> {
                    existing.updateScores(
                            scoreResult.emotionScore(),
                            scoreResult.analysisScore(),
                            scoreResult.criticismScore(),
                            scoreResult.empathyScore(),
                            scoreResult.creativityScore(),
                            scoreResult.topType(),
                            scoreResult.middleType(),
                            scoreResult.growthType()
                    );
                    return existing;
                })
                .orElseGet(() -> ThinkingAnalysis.builder()
                        .reviewId(review.getId())
                        .userId(review.getUserId())
                        .emotionScore(scoreResult.emotionScore())
                        .analysisScore(scoreResult.analysisScore())
                        .criticismScore(scoreResult.criticismScore())
                        .empathyScore(scoreResult.empathyScore())
                        .creativityScore(scoreResult.creativityScore())
                        .topType(scoreResult.topType())
                        .middleType(scoreResult.middleType())
                        .growthType(scoreResult.growthType())
                        .build());

        ThinkingAnalysis saved = thinkingAnalysisRepository.save(analysis);

        log.info("사고유형 분석 완료 - reviewId: {}, userId: {}", reviewId, review.getUserId());

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ThinkingAnalysisResponse getAnalysis(Long reviewId) {
        ThinkingAnalysis analysis = thinkingAnalysisRepository.findByReviewId(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("분석 결과가 없습니다. 먼저 분석을 실행해주세요."));

        return toResponse(analysis);
    }

    private ThinkingAnalysisResponse toResponse(ThinkingAnalysis analysis) {
        return ThinkingAnalysisResponse.builder()
                .reviewId(analysis.getReviewId())
                .userId(analysis.getUserId())
                .emotionScore(analysis.getEmotionScore())
                .analysisScore(analysis.getAnalysisScore())
                .criticismScore(analysis.getCriticismScore())
                .empathyScore(analysis.getEmpathyScore())
                .creativityScore(analysis.getCreativityScore())
                .topType(analysis.getTopType())
                .middleType(analysis.getMiddleType())
                .growthType(analysis.getGrowthType())
                .build();
    }

    private ScoreResult calculateScores(String content) {
        String text = normalize(content);

        Map<ThinkingType, Integer> scores = new EnumMap<>(ThinkingType.class);
        for (ThinkingType type : ThinkingType.values()) {
            scores.put(type, 15);
        }

        List<String> sentences = splitSentences(text);
        Map<ThinkingType, LinkedHashMap<String, Integer>> keywordWeights = buildKeywordWeights();
        Map<ThinkingType, Map<String, List<String>>> negativePatterns = buildNegativePatterns();

        for (String sentence : sentences) {
            applySentenceScore(
                    sentence,
                    scores,
                    ThinkingType.EMOTION,
                    keywordWeights.get(ThinkingType.EMOTION),
                    negativePatterns.get(ThinkingType.EMOTION)
            );

            applySentenceScore(
                    sentence,
                    scores,
                    ThinkingType.ANALYSIS,
                    keywordWeights.get(ThinkingType.ANALYSIS),
                    negativePatterns.get(ThinkingType.ANALYSIS)
            );

            applySentenceScore(
                    sentence,
                    scores,
                    ThinkingType.CRITICISM,
                    keywordWeights.get(ThinkingType.CRITICISM),
                    negativePatterns.get(ThinkingType.CRITICISM)
            );

            applySentenceScore(
                    sentence,
                    scores,
                    ThinkingType.EMPATHY,
                    keywordWeights.get(ThinkingType.EMPATHY),
                    negativePatterns.get(ThinkingType.EMPATHY)
            );

            applySentenceScore(
                    sentence,
                    scores,
                    ThinkingType.CREATIVITY,
                    keywordWeights.get(ThinkingType.CREATIVITY),
                    negativePatterns.get(ThinkingType.CREATIVITY)
            );
        }

        applyLengthBonus(text, scores);

        List<Map.Entry<ThinkingType, Integer>> sorted = scores.entrySet().stream()
                .sorted((a, b) -> {
                    int scoreCompare = Integer.compare(b.getValue(), a.getValue());
                    if (scoreCompare != 0) return scoreCompare;
                    return a.getKey().name().compareTo(b.getKey().name());
                })
                .toList();

        ThinkingType topType = sorted.get(0).getKey();
        ThinkingType middleType = sorted.get(1).getKey();
        ThinkingType growthType = sorted.get(sorted.size() - 1).getKey();

        return new ScoreResult(
                clamp(scores.get(ThinkingType.EMOTION)),
                clamp(scores.get(ThinkingType.ANALYSIS)),
                clamp(scores.get(ThinkingType.CRITICISM)),
                clamp(scores.get(ThinkingType.EMPATHY)),
                clamp(scores.get(ThinkingType.CREATIVITY)),
                topType,
                middleType,
                growthType
        );
    }

    private String normalize(String content) {
        if (content == null) {
            return "";
        }

        return content.toLowerCase()
                .replace("\r", "\n")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private List<String> splitSentences(String text) {
        if (text.isBlank()) {
            return List.of();
        }

        return Arrays.stream(text.split("[.!?\\n]+"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }

    private Map<ThinkingType, LinkedHashMap<String, Integer>> buildKeywordWeights() {
        Map<ThinkingType, LinkedHashMap<String, Integer>> map = new EnumMap<>(ThinkingType.class);

        LinkedHashMap<String, Integer> emotion = new LinkedHashMap<>();
        emotion.put("감동", 9);
        emotion.put("눈물", 9);
        emotion.put("설렜", 8);
        emotion.put("슬펐", 8);
        emotion.put("기뻤", 8);
        emotion.put("행복", 7);
        emotion.put("불안", 7);
        emotion.put("외롭", 7);
        emotion.put("두려", 7);
        emotion.put("즐거", 7);
        emotion.put("먹먹", 8);
        emotion.put("마음", 4);
        map.put(ThinkingType.EMOTION, emotion);

        LinkedHashMap<String, Integer> analysis = new LinkedHashMap<>();
        analysis.put("구조", 8);
        analysis.put("상징", 8);
        analysis.put("맥락", 8);
        analysis.put("논리", 8);
        analysis.put("원인", 7);
        analysis.put("의미", 7);
        analysis.put("해석", 7);
        analysis.put("의도", 7);
        analysis.put("전개", 6);
        analysis.put("이유", 6);
        analysis.put("관계", 6);
        analysis.put("설명", 6);
        analysis.put("이해", 5); // "이해는 됐다" 같은 표현을 분석 쪽에서도 일부 반영
        map.put(ThinkingType.ANALYSIS, analysis);

        LinkedHashMap<String, Integer> criticism = new LinkedHashMap<>();
        criticism.put("비판", 9);
        criticism.put("모순", 9);
        criticism.put("부족", 8);
        criticism.put("문제", 8);
        criticism.put("한계", 8);
        criticism.put("불필요", 8);
        criticism.put("설득력", 7);
        criticism.put("아쉽", 7);
        criticism.put("약하", 7);
        criticism.put("개선", 6);
        criticism.put("억지", 8);
        map.put(ThinkingType.CRITICISM, criticism);

        LinkedHashMap<String, Integer> empathy = new LinkedHashMap<>();
        empathy.put("공감", 9);
        empathy.put("감정이입", 9);
        empathy.put("위로", 8);
        empathy.put("이해", 6);
        empathy.put("입장", 7);
        empathy.put("안타까", 7);
        empathy.put("나도", 6);
        empathy.put("비슷", 6);
        empathy.put("함께", 6);
        empathy.put("닮았", 6);
        map.put(ThinkingType.EMPATHY, empathy);

        LinkedHashMap<String, Integer> creativity = new LinkedHashMap<>();
        creativity.put("다른 결말", 10);
        creativity.put("재해석", 9);
        creativity.put("상상", 9);
        creativity.put("독특", 8);
        creativity.put("만약", 8);
        creativity.put("새롭", 8);
        creativity.put("떠올랐", 7);
        creativity.put("다르게", 7);
        creativity.put("흥미롭", 7);
        creativity.put("확장", 7);
        creativity.put("가능성", 6);
        map.put(ThinkingType.CREATIVITY, creativity);

        return map;
    }

    /**
     * 키워드별 부정 패턴
     * 문장 전체가 아니라, 해당 키워드에 대해서만 따로 확인한다.
     */
    private Map<ThinkingType, Map<String, List<String>>> buildNegativePatterns() {
        Map<ThinkingType, Map<String, List<String>>> map = new EnumMap<>(ThinkingType.class);

        Map<String, List<String>> emotion = new HashMap<>();
        emotion.put("감동", List.of("감동적이지 않", "감동이 없", "감동은 없"));
        emotion.put("설렜", List.of("설레지 않"));
        emotion.put("슬펐", List.of("슬프지 않"));
        emotion.put("행복", List.of("행복하지 않"));
        emotion.put("즐거", List.of("즐겁지 않", "재미없"));
        emotion.put("흥미롭", List.of("흥미롭지 않"));
        map.put(ThinkingType.EMOTION, emotion);

        Map<String, List<String>> analysis = new HashMap<>();
        analysis.put("이해", List.of("이해되지 않", "이해가 안", "이해는 안", "잘 이해 안"));
        analysis.put("논리", List.of("논리가 부족", "논리가 약"));
        analysis.put("의미", List.of("의미를 모르", "의미가 없"));
        analysis.put("맥락", List.of("맥락을 모르", "맥락이 없"));
        map.put(ThinkingType.ANALYSIS, analysis);

        Map<String, List<String>> criticism = new HashMap<>();
        criticism.put("문제", List.of("문제는 없"));
        criticism.put("아쉽", List.of("아쉽지 않"));
        criticism.put("부족", List.of("부족하지 않"));
        criticism.put("한계", List.of("한계가 없"));
        criticism.put("비판", List.of("비판할 부분은 없"));
        map.put(ThinkingType.CRITICISM, criticism);

        Map<String, List<String>> empathy = new HashMap<>();
        empathy.put("공감", List.of("공감되지 않", "공감이 안", "전혀 공감되지 않"));
        empathy.put("감정이입", List.of("감정이입이 안"));
        empathy.put("이해", List.of("이해가 안", "이해되지 않", "입장이 이해되지 않"));
        empathy.put("입장", List.of("입장이 이해되지 않", "입장이 납득되지 않"));
        map.put(ThinkingType.EMPATHY, empathy);

        Map<String, List<String>> creativity = new HashMap<>();
        creativity.put("새롭", List.of("새롭지 않"));
        creativity.put("흥미롭", List.of("흥미롭지 않"));
        creativity.put("독특", List.of("독특하지 않"));
        creativity.put("상상", List.of("상상되지 않"));
        creativity.put("다르게", List.of("다르게 느껴지지 않"));
        map.put(ThinkingType.CREATIVITY, creativity);

        return map;
    }

    private void applySentenceScore(
            String sentence,
            Map<ThinkingType, Integer> scores,
            ThinkingType type,
            LinkedHashMap<String, Integer> keywords,
            Map<String, List<String>> keywordNegativePatterns
    ) {
        int total = 0;

        for (Map.Entry<String, Integer> entry : keywords.entrySet()) {
            String keyword = entry.getKey();
            int weight = entry.getValue();

            List<Integer> positions = findKeywordPositions(sentence, keyword);
            if (positions.isEmpty()) {
                continue;
            }

            for (int position : positions) {
                if (isNegatedNearKeyword(sentence, keyword, position, keywordNegativePatterns)) {
                    total -= Math.max(2, weight / 2);
                } else {
                    total += weight;
                }
            }
        }

        scores.put(type, scores.get(type) + total);
    }

    private List<Integer> findKeywordPositions(String sentence, String keyword) {
        List<Integer> positions = new ArrayList<>();
        int idx = 0;

        while ((idx = sentence.indexOf(keyword, idx)) != -1) {
            positions.add(idx);
            idx += keyword.length();
        }

        return positions;
    }

    /**
     * 키워드 근처 8글자 범위 안의 일반 부정어 + 키워드 전용 부정 패턴 확인
     */
    private boolean isNegatedNearKeyword(
            String sentence,
            String keyword,
            int keywordIndex,
            Map<String, List<String>> keywordNegativePatterns
    ) {
        List<String> specificPatterns = keywordNegativePatterns.getOrDefault(keyword, List.of());
        for (String pattern : specificPatterns) {
            if (sentence.contains(pattern)) {
                return true;
            }
        }

        int start = Math.max(0, keywordIndex - 8);
        int end = Math.min(sentence.length(), keywordIndex + keyword.length() + 8);
        String window = sentence.substring(start, end);

        return containsAny(window, List.of("안", "않", "못", "아니", "없", "별로", "전혀"));
    }

    private boolean containsAny(String text, List<String> patterns) {
        for (String pattern : patterns) {
            if (text.contains(pattern)) {
                return true;
            }
        }
        return false;
    }

    private void applyLengthBonus(String text, Map<ThinkingType, Integer> scores) {
        int length = text.length();

        int bonus;
        if (length >= 1000) {
            bonus = 8;
        } else if (length >= 600) {
            bonus = 6;
        } else if (length >= 300) {
            bonus = 4;
        } else if (length >= 150) {
            bonus = 2;
        } else {
            bonus = 0;
        }

        for (ThinkingType type : ThinkingType.values()) {
            scores.put(type, scores.get(type) + bonus);
        }
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private record ScoreResult(
            Integer emotionScore,
            Integer analysisScore,
            Integer criticismScore,
            Integer empathyScore,
            Integer creativityScore,
            ThinkingType topType,
            ThinkingType middleType,
            ThinkingType growthType
    ) {
    }
}