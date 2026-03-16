package com.example.Yuhbaek.service.Home;

import com.example.Yuhbaek.config.Home.AladinApiConfig;
import com.example.Yuhbaek.dto.Home.BookRecommendationResponse;
import com.example.Yuhbaek.dto.Home.BookRecommendationResponse.RecommendedBook;
import com.example.Yuhbaek.dto.Home.BookRecommendationResponse.RecommendationMetadata;
import com.example.Yuhbaek.entity.SignUp.Genre;
import com.example.Yuhbaek.entity.SignUp.ReadingStyle;
import com.example.Yuhbaek.entity.SignUp.UserEntity;
import com.example.Yuhbaek.entity.SignUp.UserPreference;
import com.example.Yuhbaek.repository.SignUp.UserPreferenceRepository;
import com.example.Yuhbaek.repository.SignUp.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookRecommendationService {

    private final WebClient webClient;
    private final AladinApiConfig aladinApiConfig;
    private final UserRepository userRepository;
    private final UserPreferenceRepository preferenceRepository;
    private final ObjectMapper objectMapper;

    // 장르별 검색 키워드 매핑
    private static final Map<String, List<String>> GENRE_KEYWORDS = Map.ofEntries(
            Map.entry("소설", Arrays.asList("소설", "문학", "이야기")),
            Map.entry("시/에세이", Arrays.asList("에세이", "시", "수필")),
            Map.entry("시_에세이", Arrays.asList("에세이", "시", "수필")),
            Map.entry("자기계발", Arrays.asList("자기계발", "성공", "동기부여", "자존감")),
            Map.entry("인문", Arrays.asList("인문", "철학", "역사", "사회")),
            Map.entry("경제/경영", Arrays.asList("경제", "경영", "투자", "재테크")),
            Map.entry("경제_경영", Arrays.asList("경제", "경영", "투자", "재테크")),
            Map.entry("과학", Arrays.asList("과학", "기술", "IT", "공학")),
            Map.entry("예술", Arrays.asList("예술", "미술", "음악", "디자인")),
            Map.entry("여행", Arrays.asList("여행", "관광", "여행기")),
            Map.entry("건강", Arrays.asList("건강", "의학", "운동", "다이어트")),
            Map.entry("요리", Arrays.asList("요리", "레시피", "음식"))
    );

    /**
     * 사용자 취향 기반 책 추천 (3권)
     */
    @Transactional(readOnly = true)
    public BookRecommendationResponse recommendBooks(Long userId) {
        try {
            UserEntity user = userRepository.findById(userId)
                    .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다"));

            UserPreference preference = preferenceRepository.findByUser(user)
                    .orElse(null);

            if (preference == null || preference.getGenres().isEmpty()) {
                log.info("취향 정보 없음 - 인기 도서 추천: userId={}", userId);
                return recommendPopularBooks(userId);
            }

            log.info("취향 기반 추천 시작: userId={}, genres={}", userId, preference.getGenres());
            return recommendByPreference(user, preference);

        } catch (Exception e) {
            log.error("책 추천 실패: userId={}, error={}", userId, e.getMessage(), e);
            return BookRecommendationResponse.builder()
                    .success(false)
                    .message("책 추천 중 오류가 발생했습니다: " + e.getMessage())
                    .recommendations(Collections.emptyList())
                    .build();
        }
    }

    /**
     * 알라딘 API로 키워드 검색
     */
    private List<RecommendedBook> searchAladinBooks(String keyword, String genre, UserPreference preference) {
        try {
            String response = webClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .scheme("http")
                            .host("www.aladin.co.kr")
                            .path("/ttb/api/ItemSearch.aspx")
                            .queryParam("ttbkey", aladinApiConfig.getApiKey())
                            .queryParam("Query", keyword)
                            .queryParam("QueryType", "Keyword")
                            .queryParam("SearchTarget", "Book")
                            .queryParam("MaxResults", 10)
                            .queryParam("start", 1)
                            .queryParam("output", "js")
                            .queryParam("Version", "20131101")
                            .build())
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            return parseAladinSearchResponse(response, genre, preference);

        } catch (Exception e) {
            log.warn("알라딘 검색 실패: keyword={}, error={}", keyword, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * 알라딘 검색 응답 파싱
     */
    private List<RecommendedBook> parseAladinSearchResponse(String jsonResponse, String genre, UserPreference preference) {
        List<RecommendedBook> books = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(jsonResponse);
            JsonNode itemsNode = root.path("item");

            if (itemsNode.isArray()) {
                for (JsonNode item : itemsNode) {
                    String title = item.path("title").asText();
                    String author = item.path("author").asText();
                    String publisher = item.path("publisher").asText();
                    String cover = item.path("cover").asText();
                    String isbn = item.path("isbn13").asText();
                    int price = item.path("priceSales").asInt();
                    String description = item.path("description").asText();

                    double matchScore = calculateMatchScoreFromStrings(title, description, genre, preference);

                    List<String> styleNames = preference.getReadingStyles().stream()
                            .map(ReadingStyle::name)
                            .collect(Collectors.toList());
                    String matchReason = generateMatchReason(genre, styleNames);

                    books.add(RecommendedBook.builder()
                            .title(title)
                            .authors(Collections.singletonList(author))
                            .publisher(publisher)
                            .thumbnail(cover)
                            .isbn(isbn)
                            .price(price)
                            .description(description)
                            .matchScore(matchScore)
                            .matchReason(matchReason)
                            .build());
                }
            }
        } catch (Exception e) {
            log.error("알라딘 응답 파싱 실패: {}", e.getMessage(), e);
        }
        return books;
    }

    /**
     * 취향 기반 추천
     */
    private BookRecommendationResponse recommendByPreference(UserEntity user, UserPreference preference) {
        List<RecommendedBook> allRecommendations = new ArrayList<>();

        List<String> genreNames = preference.getGenres().stream()
                .map(Genre::name)
                .collect(Collectors.toList());

        int booksPerGenre = Math.max(7, 20 / genreNames.size());

        for (String genre : genreNames) {
            List<String> keywords = GENRE_KEYWORDS.getOrDefault(genre, Arrays.asList(genre));
            int genreBookCount = 0;

            for (String keyword : keywords) {
                List<RecommendedBook> genreBooks = searchAladinBooks(keyword, genre, preference);
                allRecommendations.addAll(genreBooks);
                genreBookCount += genreBooks.size();

                if (genreBookCount >= booksPerGenre) {
                    break;
                }
            }
        }

        List<RecommendedBook> topRecommendations = selectDiverseRecommendations(allRecommendations, 3);

        List<String> readingStyleNames = preference.getReadingStyles().stream()
                .map(ReadingStyle::name)
                .collect(Collectors.toList());

        RecommendationMetadata metadata = RecommendationMetadata.builder()
                .userId(user.getId())
                .basedOnGenres(genreNames)
                .basedOnStyles(readingStyleNames)
                .recommendationType("preference_based")
                .build();

        return BookRecommendationResponse.builder()
                .success(true)
                .message("취향 기반 추천이 완료되었습니다")
                .recommendations(topRecommendations)
                .metadata(metadata)
                .build();
    }

    /**
     * 인기 도서 추천 (취향 정보 없을 때) - 알라딘 베스트셀러 API 사용
     */
    private BookRecommendationResponse recommendPopularBooks(Long userId) {
        List<RecommendedBook> recommendations = new ArrayList<>();

        try {
            String response = webClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .scheme("http")
                            .host("www.aladin.co.kr")
                            .path("/ttb/api/ItemList.aspx")
                            .queryParam("ttbkey", aladinApiConfig.getApiKey())
                            .queryParam("QueryType", "Bestseller")
                            .queryParam("MaxResults", 3)
                            .queryParam("start", 1)
                            .queryParam("SearchTarget", "Book")
                            .queryParam("output", "js")
                            .queryParam("Version", "20131101")
                            .build())
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            JsonNode root = objectMapper.readTree(response);
            JsonNode itemsNode = root.path("item");

            if (itemsNode.isArray()) {
                for (JsonNode item : itemsNode) {
                    recommendations.add(RecommendedBook.builder()
                            .title(item.path("title").asText())
                            .authors(Collections.singletonList(item.path("author").asText()))
                            .publisher(item.path("publisher").asText())
                            .thumbnail(item.path("cover").asText())
                            .isbn(item.path("isbn13").asText())
                            .price(item.path("priceSales").asInt())
                            .description(item.path("description").asText())
                            .matchScore(70.0)
                            .matchReason("인기 도서")
                            .build());
                }
            }
        } catch (Exception e) {
            log.warn("인기 도서 조회 실패: {}", e.getMessage());
        }

        RecommendationMetadata metadata = RecommendationMetadata.builder()
                .userId(userId)
                .basedOnGenres(Collections.emptyList())
                .basedOnStyles(Collections.emptyList())
                .recommendationType("popular")
                .build();

        return BookRecommendationResponse.builder()
                .success(true)
                .message("인기 도서를 추천합니다. 취향 설문을 작성하면 더 정확한 추천을 받을 수 있습니다.")
                .recommendations(recommendations)
                .metadata(metadata)
                .build();
    }

    /**
     * 매칭 점수 계산 (String 기반)
     */
    private double calculateMatchScoreFromStrings(String title, String description, String matchedGenre, UserPreference preference) {
        double score = 80.0;

        String bookInfo = (title + " " + description).toLowerCase();

        for (Genre genre : preference.getGenres()) {
            if (bookInfo.contains(genre.name().toLowerCase())) {
                score += 5.0;
            }
        }

        for (ReadingStyle style : preference.getReadingStyles()) {
            String styleName = style.name();
            if (styleName.equals("빠른_전개") && bookInfo.contains("스릴")) {
                score += 3.0;
            } else if (styleName.equals("감동적인") && bookInfo.contains("감동")) {
                score += 3.0;
            } else if (styleName.equals("깊이_있는") && bookInfo.contains("철학")) {
                score += 3.0;
            }
        }

        return Math.min(score, 100.0);
    }

    /**
     * 다양한 장르의 책을 선택 (각 장르에서 최소 1개씩)
     */
    private List<RecommendedBook> selectDiverseRecommendations(List<RecommendedBook> allBooks, int count) {
        if (allBooks.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, List<RecommendedBook>> booksByGenre = allBooks.stream()
                .collect(Collectors.groupingBy(RecommendedBook::getMatchReason));

        List<RecommendedBook> selected = new ArrayList<>();
        List<String> genres = new ArrayList<>(booksByGenre.keySet());

        for (String genre : genres) {
            if (selected.size() >= count) break;

            List<RecommendedBook> genreBooks = booksByGenre.get(genre);
            RecommendedBook topBook = genreBooks.stream()
                    .max(Comparator.comparingDouble(RecommendedBook::getMatchScore))
                    .orElse(null);

            if (topBook != null && !selected.contains(topBook)) {
                selected.add(topBook);
            }
        }

        if (selected.size() < count) {
            List<RecommendedBook> remaining = allBooks.stream()
                    .filter(book -> !selected.contains(book))
                    .sorted(Comparator.comparingDouble(RecommendedBook::getMatchScore).reversed())
                    .limit(count - selected.size())
                    .collect(Collectors.toList());
            selected.addAll(remaining);
        }

        return selected.stream()
                .sorted(Comparator.comparingDouble(RecommendedBook::getMatchScore).reversed())
                .limit(count)
                .collect(Collectors.toList());
    }

    /**
     * 추천 이유 생성
     */
    private String generateMatchReason(String genre, List<String> styles) {
        StringBuilder reason = new StringBuilder();
        String displayGenre = genre.replace("_", "/");
        reason.append(displayGenre).append(" 장르를 좋아하시는 회원님께 추천합니다");

        if (!styles.isEmpty()) {
            String displayStyles = styles.stream()
                    .map(s -> s.replace("_", " "))
                    .collect(Collectors.joining(", "));
            reason.append(" (").append(displayStyles).append(" 스타일)");
        }

        return reason.toString();
    }
}