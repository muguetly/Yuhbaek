package com.example.Yuhbaek.service.recommend;

import com.example.Yuhbaek.dto.BookReview.AladinBookSearchResponse;
import com.example.Yuhbaek.dto.recommend.RecommendationResponse;
import com.example.Yuhbaek.dto.recommend.RecommendedBookItemResponse;
import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.MyPage.BookWishlist;
import com.example.Yuhbaek.entity.MyPage.UserReadCompletion;
import com.example.Yuhbaek.entity.SignUp.UserEntity;
import com.example.Yuhbaek.entity.diagnosis.FinalDiagnosis;
import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.entity.thinking.UserStrategyWeight;
import com.example.Yuhbaek.repository.BookReview.BookReviewRepository;
import com.example.Yuhbaek.repository.MyPage.BookWishlistRepository;
import com.example.Yuhbaek.repository.MyPage.UserReadCompletionRepository;
import com.example.Yuhbaek.repository.SignUp.UserRepository;
import com.example.Yuhbaek.repository.diagnosis.FinalDiagnosisRepository;
import com.example.Yuhbaek.repository.thinking.UserStrategyWeightRepository;
import com.example.Yuhbaek.service.BookReview.AladinBookSearchService;
import com.example.Yuhbaek.service.rag.EmbeddingService;
import com.example.Yuhbaek.service.rag.PineconeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class RecommendationService {

    private final FinalDiagnosisRepository finalDiagnosisRepository;
    private final BookReviewRepository bookReviewRepository;
    private final AladinBookSearchService aladinBookSearchService;

    private final UserRepository userRepository;
    private final BookWishlistRepository wishlistRepository;
    private final UserReadCompletionRepository completionRepository;
    private final UserStrategyWeightRepository userStrategyWeightRepository;

    private final EmbeddingService embeddingService;
    private final PineconeService pineconeService;

    public RecommendationResponse recommend(Long userId) {

        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        List<FinalDiagnosis> diagnoses = finalDiagnosisRepository.findByUserIdOrderByCreatedAtDesc(userId);

        if (diagnoses.isEmpty()) {
            throw new IllegalArgumentException("자가진단 결과가 없습니다.");
        }

        List<BookReview> reviews = bookReviewRepository.findByUserIdOrderByCreatedAtDesc(userId);
        List<BookWishlist> wishlists = wishlistRepository.findByUserOrderByCreatedAtDesc(user);
        List<UserReadCompletion> completions = completionRepository.findByUserOrderByCompletedAtDesc(user);
        List<UserStrategyWeight> weights = userStrategyWeightRepository.findByUserId(userId);

        ThinkingType preferenceType = findPreferenceType(diagnoses, weights);
        ThinkingType growthType = findGrowthType(diagnoses, weights);

        String dominantCategory = analyzeDominantCategory(reviews);

        List<Map<String, Object>> ragPatterns = searchRagPatterns(
                userId,
                preferenceType,
                growthType,
                dominantCategory,
                reviews
        );

        Set<String> excludedIsbns = buildExcludedIsbns(reviews, completions);
        Set<String> wishIsbns = wishlists.stream()
                .map(BookWishlist::getBookIsbn)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Set<String> preferredAuthors = buildPreferredAuthors(reviews, wishlists);

        RecommendedBookItemResponse preferenceBook = recommendOneBook(
                preferenceType,
                dominantCategory,
                true,
                excludedIsbns,
                wishIsbns,
                preferredAuthors,
                ragPatterns
        );

        RecommendedBookItemResponse growthBook = recommendOneBook(
                growthType,
                dominantCategory,
                false,
                excludedIsbns,
                wishIsbns,
                preferredAuthors,
                ragPatterns
        );

        log.info("추천 완료 - userId: {}, preferenceType: {}, growthType: {}, category: {}",
                userId, preferenceType, growthType, dominantCategory);

        return RecommendationResponse.builder()
                .preferenceBook(preferenceBook)
                .growthBook(growthBook)
                .build();
    }

    private RecommendedBookItemResponse recommendOneBook(
            ThinkingType targetType,
            String dominantCategory,
            boolean preferenceMode,
            Set<String> excludedIsbns,
            Set<String> wishIsbns,
            Set<String> preferredAuthors,
            List<Map<String, Object>> ragPatterns
    ) {
        List<String> queries = buildQueries(targetType, dominantCategory, preferenceMode);

        List<BookCandidate> candidates = new ArrayList<>();

        for (String query : queries) {
            try {
                AladinBookSearchResponse result = aladinBookSearchService.searchBooksByKeyword(query);

                if (result == null || result.getBooks() == null) {
                    continue;
                }

                for (AladinBookSearchResponse.BookItem item : result.getBooks()) {
                    String isbn = getBookIsbn(item);

                    if (isbn.isBlank()) {
                        continue;
                    }

                    if (excludedIsbns.contains(isbn)) {
                        continue;
                    }

                    if (excludedIsbns.contains(item.getIsbn13())) {
                        continue;
                    }

                    double score = calculateScore(
                            item,
                            targetType,
                            dominantCategory,
                            preferenceMode,
                            wishIsbns,
                            preferredAuthors,
                            ragPatterns
                    );

                    candidates.add(new BookCandidate(item, score, query));
                }

            } catch (Exception e) {
                log.warn("추천 후보 검색 실패 - query: {}", query, e);
            }
        }

        BookCandidate selected = candidates.stream()
                .collect(Collectors.toMap(
                        c -> getBookIsbn(c.book()),
                        c -> c,
                        (a, b) -> a.score() >= b.score() ? a : b
                ))
                .values()
                .stream()
                .max(Comparator.comparingDouble(BookCandidate::score))
                .orElseThrow(() -> new IllegalArgumentException("추천할 책을 찾지 못했습니다."));

        return toRecommendedBook(
                selected,
                targetType,
                dominantCategory,
                preferenceMode,
                ragPatterns
        );
    }
    private String getBookIsbn(AladinBookSearchResponse.BookItem item) {
        if (item.getIsbn13() != null && !item.getIsbn13().isBlank()) {
            return item.getIsbn13();
        }

        if (item.getIsbn() != null && !item.getIsbn().isBlank()) {
            return item.getIsbn();
        }

        return "";
    }
    private double calculateScore(
            AladinBookSearchResponse.BookItem book,
            ThinkingType targetType,
            String dominantCategory,
            boolean preferenceMode,
            Set<String> wishIsbns,
            Set<String> preferredAuthors,
            List<Map<String, Object>> ragPatterns
    ) {
        double score = 0;

        String title = safe(book.getTitle());
        String author = safe(book.getAuthor());
        String category = safe(book.getCategoryName());
        String description = safe(book.getDescription());
        String isbn = safe(book.getIsbn13());

        score += 50;

        score += thinkingTypeKeywordScore(targetType, title + " " + category + " " + description);

        if (dominantCategory != null && !dominantCategory.isBlank()) {
            if (normalizeCategory(category).equals(dominantCategory)) {
                score += preferenceMode ? 20 : 5;
            } else {
                score += preferenceMode ? 0 : 12;
            }
        }

        if (wishIsbns.contains(isbn)) {
            score += preferenceMode ? 30 : 5;
        }

        if (!author.isBlank() && preferredAuthors.stream().anyMatch(author::contains)) {
            score += preferenceMode ? 15 : 3;
        }

        score += ragSimilarityHintScore(description, ragPatterns);

        return score;
    }

    private double thinkingTypeKeywordScore(ThinkingType type, String text) {
        if (type == null || text == null) return 0;

        String lower = text.toLowerCase();

        Map<ThinkingType, List<String>> keywords = Map.of(
                ThinkingType.EMOTION, List.of("감정", "상처", "슬픔", "사랑", "상실", "외로움", "마음"),
                ThinkingType.ANALYSIS, List.of("철학", "사회", "구조", "심리", "원인", "세계", "역사", "관계"),
                ThinkingType.CRITICISM, List.of("비판", "문제", "권력", "불평등", "사회", "현실", "부조리", "풍자"),
                ThinkingType.EMPATHY, List.of("공감", "치유", "관계", "가족", "인물", "성장", "위로", "이해"),
                ThinkingType.CREATIVITY, List.of("상상", "판타지", "미래", "SF", "모험", "세계관", "기묘", "환상")
        );

        double score = 0;

        for (String keyword : keywords.getOrDefault(type, List.of())) {
            if (lower.contains(keyword.toLowerCase())) {
                score += 8;
            }
        }

        return score;
    }

    private double ragSimilarityHintScore(String description, List<Map<String, Object>> ragPatterns) {
        if (description == null || description.isBlank() || ragPatterns == null || ragPatterns.isEmpty()) {
            return 0;
        }

        double score = 0;
        String lowerDescription = description.toLowerCase();

        for (Map<String, Object> pattern : ragPatterns) {
            String summary = String.valueOf(pattern.getOrDefault("summary", "")).toLowerCase();

            if (summary.isBlank()) continue;

            String[] tokens = summary.split("[\\s,./]+");

            int matched = 0;
            for (String token : tokens) {
                if (token.length() >= 2 && lowerDescription.contains(token)) {
                    matched++;
                }
            }

            if (matched >= 2) {
                score += 10;
            } else if (matched == 1) {
                score += 4;
            }
        }

        return Math.min(score, 20);
    }

    private List<String> buildQueries(
            ThinkingType type,
            String dominantCategory,
            boolean preferenceMode
    ) {
        List<String> queries = new ArrayList<>();

        switch (type) {
            case EMOTION -> {
                queries.add("감정");
                queries.add("소설");
                queries.add("에세이");
            }
            case ANALYSIS -> {
                queries.add("심리");
                queries.add("철학");
                queries.add("인문");
            }
            case CRITICISM -> {
                queries.add("사회");
                queries.add("비판");
                queries.add("문학");
            }
            case EMPATHY -> {
                queries.add("관계");
                queries.add("공감");
                queries.add("치유");
            }
            case CREATIVITY -> {
                queries.add("판타지");
                queries.add("SF");
                queries.add("상상");
            }
        }

        if (dominantCategory != null && !dominantCategory.isBlank()) {
            queries.add(0, dominantCategory);
        }

        queries.add("베스트셀러");
        queries.add("문학");

        return queries.stream()
                .distinct()
                .toList();
    }

    private ThinkingType findPreferenceType(
            List<FinalDiagnosis> diagnoses,
            List<UserStrategyWeight> weights
    ) {
        Map<ThinkingType, Double> scores = initTypeScoreMap();

        int limit = Math.min(5, diagnoses.size());

        for (int i = 0; i < limit; i++) {
            FinalDiagnosis diagnosis = diagnoses.get(i);
            double recencyWeight = 1.0 - (i * 0.1);

            addScores(scores, diagnosis, recencyWeight);
        }

        for (UserStrategyWeight weight : weights) {
            scores.merge(weight.getThinkingType(), weight.getWeight() * 10, Double::sum);
        }

        return scores.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(ThinkingType.EMOTION);
    }

    private ThinkingType findGrowthType(
            List<FinalDiagnosis> diagnoses,
            List<UserStrategyWeight> weights
    ) {
        Map<ThinkingType, Double> scores = initTypeScoreMap();

        int limit = Math.min(5, diagnoses.size());

        for (int i = 0; i < limit; i++) {
            FinalDiagnosis diagnosis = diagnoses.get(i);
            double recencyWeight = 1.0 - (i * 0.1);

            addScores(scores, diagnosis, recencyWeight);
        }

        for (UserStrategyWeight weight : weights) {
            scores.merge(weight.getThinkingType(), weight.getWeight() * 10, Double::sum);
        }

        return scores.entrySet().stream()
                .min(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(ThinkingType.CREATIVITY);
    }

    private Map<ThinkingType, Double> initTypeScoreMap() {
        Map<ThinkingType, Double> scores = new EnumMap<>(ThinkingType.class);

        for (ThinkingType type : ThinkingType.values()) {
            scores.put(type, 0.0);
        }

        return scores;
    }

    private void addScores(
            Map<ThinkingType, Double> scores,
            FinalDiagnosis diagnosis,
            double weight
    ) {
        scores.merge(ThinkingType.EMOTION, diagnosis.getFinalEmotionScore() * weight, Double::sum);
        scores.merge(ThinkingType.ANALYSIS, diagnosis.getFinalAnalysisScore() * weight, Double::sum);
        scores.merge(ThinkingType.CRITICISM, diagnosis.getFinalCriticismScore() * weight, Double::sum);
        scores.merge(ThinkingType.EMPATHY, diagnosis.getFinalEmpathyScore() * weight, Double::sum);
        scores.merge(ThinkingType.CREATIVITY, diagnosis.getFinalCreativityScore() * weight, Double::sum);
    }

    private String analyzeDominantCategory(List<BookReview> reviews) {
        if (reviews == null || reviews.isEmpty()) return null;

        Map<String, Long> categoryCounts = reviews.stream()
                .map(BookReview::getBookCategory)
                .filter(category -> category != null && !category.isBlank())
                .map(this::normalizeCategory)
                .collect(Collectors.groupingBy(category -> category, Collectors.counting()));

        if (categoryCounts.isEmpty()) return null;

        return categoryCounts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    private Set<String> buildExcludedIsbns(
            List<BookReview> reviews,
            List<UserReadCompletion> completions
    ) {
        Set<String> excluded = new HashSet<>();

        for (BookReview review : reviews) {
            if (review.getBookIsbn() != null && !review.getBookIsbn().isBlank()) {
                excluded.add(review.getBookIsbn());
            }
        }

        for (UserReadCompletion completion : completions) {
            if (completion.getBookIsbn() != null && !completion.getBookIsbn().isBlank()) {
                excluded.add(completion.getBookIsbn());
            }
        }

        return excluded;
    }

    private Set<String> buildPreferredAuthors(
            List<BookReview> reviews,
            List<BookWishlist> wishlists
    ) {
        Set<String> authors = new HashSet<>();

        for (BookReview review : reviews) {
            if (review.getBookAuthor() != null && !review.getBookAuthor().isBlank()) {
                authors.add(review.getBookAuthor());
            }
        }

        for (BookWishlist wishlist : wishlists) {
            if (wishlist.getAuthor() != null && !wishlist.getAuthor().isBlank()) {
                authors.add(wishlist.getAuthor());
            }
        }

        return authors;
    }

    private List<Map<String, Object>> searchRagPatterns(
            Long userId,
            ThinkingType preferenceType,
            ThinkingType growthType,
            String dominantCategory,
            List<BookReview> reviews
    ) {
        try {
            String recentBooks = reviews.stream()
                    .limit(3)
                    .map(BookReview::getBookTitle)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(", "));

            String queryText = """
                    사용자 최근 독서 패턴
                    선호 사고유형: %s
                    성장 사고유형: %s
                    선호 장르: %s
                    최근 읽은 책: %s
                    """.formatted(
                    toKorean(preferenceType),
                    toKorean(growthType),
                    dominantCategory == null ? "없음" : dominantCategory,
                    recentBooks
            );

            List<Double> vector = embeddingService.embed(queryText);

            return pineconeService.query(vector, 3, String.valueOf(userId));

        } catch (Exception e) {
            log.warn("추천 RAG 패턴 검색 실패 - 규칙 기반 추천만 사용", e);
            return List.of();
        }
    }

    private RecommendedBookItemResponse toRecommendedBook(
            BookCandidate candidate,
            ThinkingType type,
            String dominantCategory,
            boolean preferenceMode,
            List<Map<String, Object>> ragPatterns
    ) {
        AladinBookSearchResponse.BookItem book = candidate.book();

        return RecommendedBookItemResponse.builder()
                .isbn(getBookIsbn(book))
                .title(book.getTitle())
                .author(book.getAuthor())
                .publisher(book.getPublisher())
                .cover(book.getCover())
                .description(book.getDescription())
                .reason(buildReason(type, dominantCategory, preferenceMode, ragPatterns, candidate.score()))
                .build();
    }

    private String buildReason(
            ThinkingType type,
            String dominantCategory,
            boolean preferenceMode,
            List<Map<String, Object>> ragPatterns,
            double score
    ) {
        String typeKorean = toKorean(type);

        StringBuilder reason = new StringBuilder();

        if (preferenceMode) {
            reason.append(typeKorean)
                    .append(" 사고가 최근 독서 흐름에서 강하게 나타나 이 성향과 잘 맞는 책으로 추천했어요.");
        } else {
            reason.append(typeKorean)
                    .append(" 사고를 더 넓혀볼 수 있도록 성장 방향의 책으로 추천했어요.");
        }

        if (dominantCategory != null && !dominantCategory.isBlank()) {
            reason.append(" 주로 ")
                    .append(dominantCategory)
                    .append(" 계열을 읽은 기록도 함께 반영했어요.");
        }

        if (ragPatterns != null && !ragPatterns.isEmpty()) {
            reason.append(" 이전 독서 요약에서 반복된 관심 흐름도 참고했어요.");
        }

        reason.append(" 추천 점수: ")
                .append(Math.round(score))
                .append("점");

        return reason.toString();
    }

    private String normalizeCategory(String category) {
        if (category == null) return "기타";

        if (category.contains("소설")) return "소설";
        if (category.contains("에세이") || category.contains("산문")) return "에세이";
        if (category.contains("인문")) return "인문";
        if (category.contains("사회")) return "사회";
        if (category.contains("철학")) return "철학";
        if (category.contains("심리")) return "심리";
        if (category.contains("자기계발")) return "자기계발";
        if (category.contains("시")) return "시";
        if (category.contains("청소년")) return "청소년";
        if (category.contains("과학")) return "과학";

        return "기타";
    }

    private String toKorean(ThinkingType type) {
        if (type == null) return "사고유형";

        return switch (type) {
            case EMOTION -> "감정형";
            case ANALYSIS -> "분석형";
            case CRITICISM -> "비평형";
            case EMPATHY -> "공감형";
            case CREATIVITY -> "창의형";
        };
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private record BookCandidate(
            AladinBookSearchResponse.BookItem book,
            double score,
            String query
    ) {
    }
}