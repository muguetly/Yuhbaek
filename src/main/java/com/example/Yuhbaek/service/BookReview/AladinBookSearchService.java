package com.example.Yuhbaek.service.BookReview;

import com.example.Yuhbaek.config.Home.AladinApiConfig;
import com.example.Yuhbaek.dto.BookReview.AladinBookSearchResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AladinBookSearchService {

    private final AladinApiConfig aladinApiConfig;
    private final WebClient webClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 책 제목으로 검색 (독후감 작성용)
     */
    public AladinBookSearchResponse searchBooks(String query) {
        return search(query, "Title");
    }

    /**
     * 키워드로 검색 (추천용)
     */
    public AladinBookSearchResponse searchBooksByKeyword(String query) {
        return search(query, "Keyword");
    }

    private AladinBookSearchResponse search(String query, String queryType) {
        try {
            String url = "http://www.aladin.co.kr/ttb/api/ItemSearch.aspx"
                    + "?ttbkey=" + aladinApiConfig.getApiKey()
                    + "&Query=" + query
                    + "&QueryType=" + queryType
                    + "&MaxResults=10"
                    + "&start=1"
                    + "&SearchTarget=Book"
                    + "&output=js"
                    + "&Version=20131101"
                    + "&Cover=Big";

            String responseBody = webClient.get()
                    .uri(url)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            return parseResponse(responseBody);

        } catch (Exception e) {
            log.error("알라딘 책 검색 실패 [queryType={}]: {}", queryType, e.getMessage(), e);
            throw new RuntimeException("책 검색 중 오류가 발생했습니다.", e);
        }
    }

    /**
     * 알라딘 API 응답 파싱
     */
    private AladinBookSearchResponse parseResponse(String responseBody) {
        try {
            String cleanedBody = responseBody.trim();
            if (cleanedBody.endsWith(";")) {
                cleanedBody = cleanedBody.substring(0, cleanedBody.length() - 1);
            }

            JsonNode root = objectMapper.readTree(cleanedBody);

            int totalResults = root.path("totalResults").asInt(0);
            JsonNode items = root.path("item");

            List<AladinBookSearchResponse.BookItem> books = new ArrayList<>();

            if (items.isArray()) {
                for (JsonNode item : items) {
                    AladinBookSearchResponse.BookItem book = AladinBookSearchResponse.BookItem.builder()
                            .title(item.path("title").asText(""))
                            .author(item.path("author").asText(""))
                            .publisher(item.path("publisher").asText(""))
                            .cover(item.path("cover").asText(""))
                            .isbn13(item.path("isbn13").asText(""))
                            .categoryName(item.path("categoryName").asText(""))
                            .description(item.path("description").asText(""))
                            .build();

                    books.add(book);
                }
            }

            return AladinBookSearchResponse.builder()
                    .totalResults(totalResults)
                    .books(books)
                    .build();

        } catch (Exception e) {
            log.error("알라딘 응답 파싱 실패: {}", e.getMessage(), e);
            throw new RuntimeException("알라딘 응답 파싱 실패", e);
        }
    }
}