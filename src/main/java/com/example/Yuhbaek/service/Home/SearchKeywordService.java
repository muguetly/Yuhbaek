package com.example.Yuhbaek.service.Home;

import com.example.Yuhbaek.entity.Home.SearchKeyword;
import com.example.Yuhbaek.entity.SignUp.UserEntity;
import com.example.Yuhbaek.repository.Home.SearchKeywordRepository;
import com.example.Yuhbaek.repository.SignUp.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class SearchKeywordService {

    private final SearchKeywordRepository searchKeywordRepository;
    private final UserRepository userRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveSearchKeyword(Long userId, String keyword) {
        try {
            if (userId == null) return; // 추가

            UserEntity user = userRepository.findById(userId)
                    .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다"));

            SearchKeyword searchKeyword = searchKeywordRepository.findByUserAndKeyword(user, keyword)
                    .orElse(SearchKeyword.builder()
                            .user(user)
                            .keyword(keyword)
                            .searchCount(0)
                            .build());

            searchKeyword.incrementSearchCount();
            searchKeywordRepository.save(searchKeyword);

            log.debug("검색어 저장/업데이트 - 사용자: {}, 검색어: {}, 검색 횟수: {}",
                    userId, keyword, searchKeyword.getSearchCount());

        } catch (Exception e) {
            log.warn("검색어 저장 실패 - 사용자: {}, 검색어: {}", userId, keyword, e);
        }
    }
}