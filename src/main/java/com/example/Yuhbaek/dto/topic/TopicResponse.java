package com.example.Yuhbaek.dto.topic;

import com.example.Yuhbaek.entity.topic.TopicRole;
import com.example.Yuhbaek.entity.thinking.ThinkingType;
import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TopicResponse {

    private Long id;
    private Long reviewId;
    private Long userId;
    private TopicRole topicRole;
    private ThinkingType thinkingType;
    private String question;
}