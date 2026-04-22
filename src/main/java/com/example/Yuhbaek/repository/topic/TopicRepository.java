package com.example.Yuhbaek.repository.topic;

import com.example.Yuhbaek.entity.topic.Topic;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TopicRepository extends JpaRepository<Topic, Long> {

    List<Topic> findByReviewIdOrderByIdAsc(Long reviewId);

    void deleteByReviewId(Long reviewId);
}