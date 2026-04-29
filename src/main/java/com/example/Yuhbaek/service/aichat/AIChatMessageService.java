package com.example.Yuhbaek.service.aichat;

import com.example.Yuhbaek.dto.aichat.AIChatExchangeResponse;
import com.example.Yuhbaek.dto.aichat.AIChatMessageCreateRequest;
import com.example.Yuhbaek.dto.aichat.AIChatMessageResponse;
import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.aichat.AIChatMessage;
import com.example.Yuhbaek.entity.aichat.AIChatRoom;
import com.example.Yuhbaek.entity.aichat.MessageRole;
import com.example.Yuhbaek.entity.aichat.RoomStatus;
import com.example.Yuhbaek.entity.thinking.ThinkingAnalysis;
import com.example.Yuhbaek.entity.topic.Topic;
import com.example.Yuhbaek.repository.BookReview.BookReviewRepository;
import com.example.Yuhbaek.repository.aichat.AIChatMessageRepository;
import com.example.Yuhbaek.repository.aichat.AIChatRoomRepository;
import com.example.Yuhbaek.repository.thinking.ThinkingAnalysisRepository;
import com.example.Yuhbaek.repository.topic.TopicRepository;
import com.example.Yuhbaek.service.rag.EmbeddingService;
import com.example.Yuhbaek.service.rag.PineconeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AIChatMessageService {

    private final AIChatRoomRepository aiChatRoomRepository;
    private final AIChatMessageRepository aiChatMessageRepository;
    private final BookReviewRepository bookReviewRepository;
    private final ThinkingAnalysisRepository thinkingAnalysisRepository;
    private final TopicRepository topicRepository;
    private final AIChatGenerationService aiChatGenerationService;

    private final EmbeddingService embeddingService;
    private final PineconeService pineconeService;

    @Transactional
    public AIChatExchangeResponse sendMessage(Long roomId, AIChatMessageCreateRequest request) {

        if (request == null || request.getContent() == null || request.getContent().trim().isEmpty()) {
            throw new IllegalArgumentException("메시지 내용이 비어 있습니다.");
        }

        AIChatRoom room = aiChatRoomRepository.findById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("채팅방을 찾을 수 없습니다."));

        if (room.getStatus() != RoomStatus.IN_PROGRESS) {
            throw new IllegalArgumentException("닫힌 채팅방입니다.");
        }

        BookReview review = bookReviewRepository.findById(room.getReviewId())
                .orElseThrow(() -> new IllegalArgumentException("독후감을 찾을 수 없습니다."));

        ThinkingAnalysis analysis = thinkingAnalysisRepository.findByReviewId(room.getReviewId())
                .orElseThrow(() -> new IllegalArgumentException("사고유형 분석 결과가 없습니다."));

        Topic topic = topicRepository.findById(room.getTopicId())
                .orElseThrow(() -> new IllegalArgumentException("발제문을 찾을 수 없습니다."));

        AIChatMessage userMessage = AIChatMessage.builder()
                .roomId(roomId)
                .role(MessageRole.USER)
                .content(request.getContent().trim())
                .build();

        AIChatMessage savedUserMessage = aiChatMessageRepository.save(userMessage);

        List<AIChatMessage> history =
                aiChatMessageRepository.findByRoomIdOrderByCreatedAtAsc(roomId);

        boolean allowPastComparison = shouldUsePastComparison(history);

        List<Map<String, Object>> pastSummaries = List.of();

        if (allowPastComparison) {
            pastSummaries = searchPastSummaries(
                    room.getUserId(),
                    room.getReviewId(),
                    request.getContent().trim()
            );
        }

        String aiReply = aiChatGenerationService.generateReply(
                review,
                analysis,
                topic,
                history,
                pastSummaries,
                allowPastComparison
        );

        AIChatMessage assistantMessage = AIChatMessage.builder()
                .roomId(roomId)
                .role(MessageRole.ASSISTANT)
                .content(aiReply)
                .build();

        AIChatMessage savedAssistantMessage =
                aiChatMessageRepository.save(assistantMessage);

        boolean finished = false;

        if (aiChatGenerationService.isClosingMessage(aiReply)) {
            room.close();
            aiChatRoomRepository.save(room);
            finished = true;

            log.info("채팅방 종료 - 5가지 사고유형 사용 완료, roomId: {}", roomId);
        }

        log.info("AI 채팅 메시지 저장 완료 - roomId: {}", roomId);

        return AIChatExchangeResponse.builder()
                .userMessage(toResponse(savedUserMessage))
                .aiMessage(toResponse(savedAssistantMessage))
                .finished(finished)
                .build();
    }

    @Transactional(readOnly = true)
    public List<AIChatMessageResponse> getMessages(Long roomId) {
        aiChatRoomRepository.findById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("채팅방을 찾을 수 없습니다."));

        return aiChatMessageRepository.findByRoomIdOrderByCreatedAtAsc(roomId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private boolean shouldUsePastComparison(List<AIChatMessage> history) {
        long userCount = history.stream()
                .filter(m -> m.getRole() == MessageRole.USER)
                .count();

        boolean alreadyUsedPastCompare = history.stream()
                .filter(m -> m.getRole() == MessageRole.ASSISTANT)
                .anyMatch(m -> m.getContent() != null && m.getContent().contains("[PAST_COMPARE]"));

        if (userCount < 3) {
            return false;
        }

        return !alreadyUsedPastCompare;
    }

    private List<Map<String, Object>> searchPastSummaries(
            Long userId,
            Long currentReviewId,
            String currentUserAnswer
    ) {
        try {
            if (currentUserAnswer == null || currentUserAnswer.isBlank()) {
                return List.of();
            }

            List<Double> vector = embeddingService.embed(currentUserAnswer);

            List<Map<String, Object>> results = pineconeService.query(
                    vector,
                    3,
                    String.valueOf(userId)
            );

            String currentReviewVectorId = "review_" + currentReviewId;

            List<Map<String, Object>> filtered = results.stream()
                    .filter(item -> item.get("id") == null || !item.get("id").equals(currentReviewVectorId))
                    .limit(2)
                    .toList();

            log.info("채팅 중 RAG 과거 요약 검색 완료 - userId: {}, 결과: {}개", userId, filtered.size());

            return filtered;

        } catch (Exception e) {
            log.warn("채팅 중 RAG 검색 실패 - 일반 질문으로 진행", e);
            return List.of();
        }
    }

    private AIChatMessageResponse toResponse(AIChatMessage message) {
        return AIChatMessageResponse.builder()
                .id(message.getId())
                .roomId(message.getRoomId())
                .role(message.getRole())
                .content(aiChatGenerationService.stripInternalTypeMarker(message.getContent()))
                .createdAt(message.getCreatedAt())
                .build();
    }
}