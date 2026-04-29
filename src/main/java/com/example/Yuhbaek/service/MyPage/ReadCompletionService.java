package com.example.Yuhbaek.service.MyPage;

import com.example.Yuhbaek.dto.MyPage.ReadCompletionResponse;
import com.example.Yuhbaek.entity.MyPage.UserReadCompletion;
import com.example.Yuhbaek.entity.SignUp.UserEntity;
import com.example.Yuhbaek.repository.MyPage.UserReadCompletionRepository;
import com.example.Yuhbaek.repository.SignUp.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class ReadCompletionService {

    private final UserReadCompletionRepository userReadCompletionRepository;
    private final UserRepository userRepository;

    public List<ReadCompletionResponse> getMyCompletions(Long userId) {
        UserEntity user = getUser(userId);

        return userReadCompletionRepository.findByUserOrderByCompletedAtDesc(user)
                .stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }

    public boolean isCompleted(Long userId, String bookIsbn) {
        UserEntity user = getUser(userId);
        return userReadCompletionRepository.existsByUserAndBookIsbn(user, bookIsbn);
    }

    @Transactional
    public void markAsCompleted(Long userId,
                                String bookIsbn,
                                String bookTitle,
                                String bookAuthor,
                                String bookCover,
                                UserReadCompletion.CompletionType completionType,
                                Long roomId) {

        UserEntity user = getUser(userId);

        var existingCompletion = userReadCompletionRepository.findByUserAndBookIsbn(user, bookIsbn);

        if (existingCompletion.isPresent()) {
            UserReadCompletion existing = existingCompletion.get();

            if (roomId != null) {
                existing.setRoomId(roomId);
                userReadCompletionRepository.save(existing);

                log.info("기존 완독 기록 roomId 업데이트 - userId: {}, isbn: {}, roomId: {}",
                        userId, bookIsbn, roomId);
            }

            log.info("이미 완독된 책 - userId: {}, isbn: {}", userId, bookIsbn);
            return;
        }

        UserReadCompletion completion = UserReadCompletion.builder()
                .user(user)
                .bookIsbn(bookIsbn)
                .bookTitle(bookTitle)
                .bookAuthor(bookAuthor)
                .bookCover(bookCover)
                .completionType(completionType)
                .roomId(roomId)
                .build();

        try {
            userReadCompletionRepository.save(completion);
            log.info("완독 저장 완료 - userId: {}, isbn: {}, type: {}, roomId: {}",
                    userId, bookIsbn, completionType, roomId);
        } catch (DataIntegrityViolationException e) {
            log.info("완독 중복 저장 무시 - userId: {}, isbn: {}", userId, bookIsbn);
        }
    }

    private UserEntity getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));
    }

    private ReadCompletionResponse convertToResponse(UserReadCompletion completion) {
        return ReadCompletionResponse.builder()
                .id(completion.getId())
                .roomId(completion.getRoomId())
                .bookIsbn(completion.getBookIsbn())
                .bookTitle(completion.getBookTitle())
                .bookAuthor(completion.getBookAuthor())
                .bookCover(completion.getBookCover())
                .completionType(completion.getCompletionType())
                .completedAt(completion.getCompletedAt())
                .build();
    }
}