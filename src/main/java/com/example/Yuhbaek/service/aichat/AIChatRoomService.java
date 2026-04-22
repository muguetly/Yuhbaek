package com.example.Yuhbaek.service.aichat;

import com.example.Yuhbaek.dto.aichat.AIChatRoomCreateRequest;
import com.example.Yuhbaek.dto.aichat.AIChatRoomResponse;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class AIChatRoomService {

    private final AIChatRoomRepository aiChatRoomRepository;
    private final AIChatMessageRepository aiChatMessageRepository;
    private final TopicRepository topicRepository;
    private final BookReviewRepository bookReviewRepository;
    private final ThinkingAnalysisRepository thinkingAnalysisRepository;
    private final AIChatGenerationService aiChatGenerationService;

    @Transactional
    public AIChatRoomResponse createRoom(AIChatRoomCreateRequest request) {
        Topic topic = topicRepository.findById(request.getTopicId())
                .orElseThrow(() -> new IllegalArgumentException("선택한 발제문을 찾을 수 없습니다."));

        if (!topic.getReviewId().equals(request.getReviewId())) {
            throw new IllegalArgumentException("독후감과 발제문 정보가 일치하지 않습니다.");
        }

        BookReview review = bookReviewRepository.findById(request.getReviewId())
                .orElseThrow(() -> new IllegalArgumentException("독후감을 찾을 수 없습니다."));

        ThinkingAnalysis analysis = thinkingAnalysisRepository.findByReviewId(request.getReviewId())
                .orElseThrow(() -> new IllegalArgumentException("사고유형 분석 결과가 없습니다."));

        AIChatRoom room = AIChatRoom.builder()
                .userId(request.getUserId())
                .reviewId(request.getReviewId())
                .topicId(request.getTopicId())
                .title("AI 독서 토론")
                .status(RoomStatus.IN_PROGRESS)
                .build();

        AIChatRoom savedRoom = aiChatRoomRepository.save(room);

        String openingMessage = aiChatGenerationService.generateOpeningMessage(review, analysis, topic);

        AIChatMessage firstAssistantMessage = AIChatMessage.builder()
                .roomId(savedRoom.getId())
                .role(MessageRole.ASSISTANT)
                .content(openingMessage)
                .build();

        aiChatMessageRepository.save(firstAssistantMessage);

        log.info("AI 채팅방 생성 완료 - roomId: {}, topicId: {}", savedRoom.getId(), topic.getId());

        return AIChatRoomResponse.builder()
                .roomId(savedRoom.getId())
                .userId(savedRoom.getUserId())
                .reviewId(savedRoom.getReviewId())
                .topicId(savedRoom.getTopicId())
                .title(savedRoom.getTitle())
                .selectedQuestion(topic.getQuestion())
                .build();
    }
}