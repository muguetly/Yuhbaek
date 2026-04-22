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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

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

    @Transactional
    public AIChatExchangeResponse sendMessage(Long roomId, AIChatMessageCreateRequest request) {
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
                .content(request.getContent())
                .build();

        AIChatMessage savedUserMessage = aiChatMessageRepository.save(userMessage);

        List<AIChatMessage> history = aiChatMessageRepository.findByRoomIdOrderByCreatedAtAsc(roomId);

        String aiReply = aiChatGenerationService.generateReply(review, analysis, topic, history);

        AIChatMessage assistantMessage = AIChatMessage.builder()
                .roomId(roomId)
                .role(MessageRole.ASSISTANT)
                .content(aiReply)
                .build();

        AIChatMessage savedAssistantMessage = aiChatMessageRepository.save(assistantMessage);

        log.info("AI 채팅 메시지 저장 완료 - roomId: {}", roomId);

        return AIChatExchangeResponse.builder()
                .userMessage(toResponse(savedUserMessage))
                .aiMessage(toResponse(savedAssistantMessage))
                .build();
    }

    @Transactional(readOnly = true)
    public List<AIChatMessageResponse> getMessages(Long roomId) {
        return aiChatMessageRepository.findByRoomIdOrderByCreatedAtAsc(roomId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private AIChatMessageResponse toResponse(AIChatMessage message) {
        return AIChatMessageResponse.builder()
                .id(message.getId())
                .roomId(message.getRoomId())
                .role(message.getRole())
                .content(message.getContent())
                .createdAt(message.getCreatedAt())
                .build();
    }
}