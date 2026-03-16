package com.example.Yuhbaek.service.Home;

import com.example.Yuhbaek.dto.Home.*;
import com.example.Yuhbaek.entity.Home.QuizEntity;
import com.example.Yuhbaek.entity.Home.UserQuizHistory;
import com.example.Yuhbaek.entity.SignUp.UserEntity;
import com.example.Yuhbaek.repository.Home.QuizRepository;
import com.example.Yuhbaek.repository.Home.UserQuizHistoryRepository;
import com.example.Yuhbaek.repository.SignUp.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class QuizService {

    private final QuizRepository quizRepository;
    private final UserQuizHistoryRepository quizHistoryRepository;
    private final UserRepository userRepository;

    /**
     * 오늘의 퀴즈 가져오기
     */
    @Transactional(readOnly = true)
    public QuizResponse getTodayQuiz(Long userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다"));

        LocalDate today = LocalDate.now();

        // 오늘 이미 퀴즈를 풀었는지 확인
        if (quizHistoryRepository.existsByUserAndQuizDate(user, today)) {
            UserQuizHistory history = quizHistoryRepository.findByUserAndQuizDate(user, today)
                    .orElseThrow(() -> new IllegalArgumentException("퀴즈 기록을 찾을 수 없습니다"));

            boolean isFinished = Boolean.TRUE.equals(history.getIsCorrect()) || history.getAttemptCount() >= 3;
            int remainingAttempts = isFinished ? 0 : Math.max(0, 3 - history.getAttemptCount());

            return QuizResponse.builder()
                    .id(history.getQuiz().getId())
                    .question(history.getQuiz().getQuestion())
                    .category(history.getQuiz().getCategory())
                    .answer(isFinished ? history.getQuiz().getAnswer() : null)
                    .explanation(isFinished ? history.getQuiz().getExplanation() : null)
                    .userAnswer(history.getUserAnswer())
                    .isCorrect(history.getIsCorrect())
                    .remainingAttempts(remainingAttempts)
                    .build();
        }

        // 랜덤 퀴즈 가져오기
        QuizEntity quiz = quizRepository.findRandomQuiz()
                .orElseThrow(() -> new IllegalArgumentException("사용 가능한 퀴즈가 없습니다"));

        // 답변 전이므로 정답과 해설은 제외
        return QuizResponse.builder()
                .id(quiz.getId())
                .question(quiz.getQuestion())
                .category(quiz.getCategory())
                .remainingAttempts(3)
                .build();
    }

    /**
     * 퀴즈 답변 제출
     */
    @Transactional
    public QuizResponse submitAnswer(Long userId, QuizAnswerRequest request) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다"));

        QuizEntity quiz = quizRepository.findById(request.getQuizId())
                .orElseThrow(() -> new IllegalArgumentException("퀴즈를 찾을 수 없습니다"));

        LocalDate today = LocalDate.now();

        // 기존 히스토리 조회
        UserQuizHistory history = quizHistoryRepository.findByUserAndQuizDate(user, today)
                .orElse(null);

        // 이미 정답 맞췄거나 3번 다 사용한 경우
        if (history != null) {
            if (Boolean.TRUE.equals(history.getIsCorrect())) {
                throw new IllegalArgumentException("이미 정답을 맞췄습니다");
            }
            if (history.getAttemptCount() >= 3) {
                throw new IllegalArgumentException("오늘 시도 횟수를 모두 사용했습니다 (3/3)");
            }
        }

        // 정답 확인
        boolean isCorrect = quiz.getAnswer().equals(request.getAnswer());

        if (history == null) {
            // 첫 시도 - 새로 생성
            history = UserQuizHistory.builder()
                    .user(user)
                    .quiz(quiz)
                    .userAnswer(request.getAnswer())
                    .isCorrect(isCorrect)
                    .attemptCount(1)
                    .quizDate(today)
                    .build();
        } else {
            // 재시도 - 업데이트
            history.setAttemptCount(history.getAttemptCount() + 1);
            history.setUserAnswer(request.getAnswer());
            history.setIsCorrect(isCorrect);
        }

        quizHistoryRepository.save(history);

        log.info("퀴즈 답변 제출 완료 - 사용자: {}, 퀴즈ID: {}, 시도횟수: {}, 정답여부: {}",
                user.getUserId(), quiz.getId(), history.getAttemptCount(), isCorrect);

        int remainingAttempts = isCorrect ? 0 : Math.max(0, 3 - history.getAttemptCount());
        boolean showAnswer = isCorrect || remainingAttempts == 0; // 정답이거나 기회 소진 시 공개

        return QuizResponse.builder()
                .id(quiz.getId())
                .question(quiz.getQuestion())
                .category(quiz.getCategory())
                .answer(showAnswer ? quiz.getAnswer() : null)
                .explanation(showAnswer ? quiz.getExplanation() : null)
                .userAnswer(request.getAnswer())
                .isCorrect(isCorrect)
                .remainingAttempts(remainingAttempts)
                .build();
    }

    /**
     * 퀴즈 통계 조회
     */
    @Transactional(readOnly = true)
    public QuizStatsResponse getQuizStats(Long userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다"));

        Long totalQuizzes = quizHistoryRepository.countTotalQuizzes(user);
        Long correctCount = quizHistoryRepository.countCorrectAnswers(user);

        double correctRate = totalQuizzes > 0 ? (correctCount * 100.0 / totalQuizzes) : 0.0;

        Integer currentStreak = quizHistoryRepository.calculateCurrentStreak(user.getId());
        if (currentStreak == null) {
            currentStreak = 0;
        }

        boolean todayCompleted = quizHistoryRepository.existsByUserAndQuizDate(user, LocalDate.now());

        return QuizStatsResponse.builder()
                .totalQuizzes(totalQuizzes.intValue())
                .correctCount(correctCount.intValue())
                .correctRate(Math.round(correctRate * 10.0) / 10.0)
                .currentStreak(currentStreak)
                .todayCompleted(todayCompleted)
                .build();
    }

    /**
     * 사용자의 퀴즈 히스토리 조회
     */
    @Transactional(readOnly = true)
    public List<QuizResponse> getQuizHistory(Long userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다"));

        List<UserQuizHistory> histories = quizHistoryRepository.findByUserOrderByQuizDateDesc(user);

        return histories.stream()
                .map(history -> QuizResponse.builder()
                        .id(history.getQuiz().getId())
                        .question(history.getQuiz().getQuestion())
                        .category(history.getQuiz().getCategory())
                        .answer(history.getQuiz().getAnswer())
                        .explanation(history.getQuiz().getExplanation())
                        .userAnswer(history.getUserAnswer())
                        .isCorrect(history.getIsCorrect())
                        .attemptCount(history.getAttemptCount())
                        .build())
                .collect(Collectors.toList());
    }
}