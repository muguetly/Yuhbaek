package com.example.Yuhbaek.repository.Home;

import com.example.Yuhbaek.entity.Home.SearchKeyword;
import com.example.Yuhbaek.entity.SignUp.UserEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SearchKeywordRepository extends JpaRepository<SearchKeyword, Long> {

    // 전체 기준 키워드 조회 (더 이상 사용 안 함)
    Optional<SearchKeyword> findByKeyword(String keyword);

    // 사용자 + 키워드로 중복 체크
    Optional<SearchKeyword> findByUserAndKeyword(UserEntity user, String keyword);

    // 사용자별 최신 검색어
    @Query("SELECT s FROM SearchKeyword s WHERE s.user = :user ORDER BY s.lastSearchedAt DESC")
    List<SearchKeyword> findRecentByUser(@Param("user") UserEntity user, Pageable pageable);

    // 사용자별 인기 검색어 (많이 검색한 순)
    @Query("SELECT s FROM SearchKeyword s WHERE s.user = :user ORDER BY s.searchCount DESC")
    List<SearchKeyword> findPopularByUser(@Param("user") UserEntity user, Pageable pageable);

    // 전체 인기 검색어
    @Query("SELECT s FROM SearchKeyword s ORDER BY s.searchCount DESC")
    List<SearchKeyword> findTopBySearchCount(Pageable pageable);
}