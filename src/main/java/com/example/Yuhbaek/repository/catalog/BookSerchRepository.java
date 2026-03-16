package com.example.Yuhbaek.repository.catalog;

import com.example.Yuhbaek.entity.catalog.AllBook;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BookSerchRepository extends JpaRepository<AllBook, Long> {

    Optional<AllBook> findByIsbn(String isbn);

    // 기존 기능 (CatalogService에서 사용)
    @Query("""
        SELECT DISTINCT COALESCE(b.genre, '기타')
        FROM AllBook b
        ORDER BY COALESCE(b.genre, '기타') ASC
    """)
    List<String> findDistinctGenres();


    // 자가진단용 (사용자가 실제 읽은 장르)
    @Query("""
        SELECT DISTINCT COALESCE(r.genre, '기타')
        FROM AIChatRoom r
        WHERE r.userId = :userId
        ORDER BY COALESCE(r.genre, '기타') ASC
    """)
    List<String> findDistinctRoomGenresByUserId(@Param("userId") Long userId);
}