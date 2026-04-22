package com.example.Yuhbaek.dto.aichat;

import com.example.Yuhbaek.entity.aichat.MessageRole;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AIChatMessageResponse {
    private Long id;
    private Long roomId;
    private MessageRole role;
    private String content;
    private LocalDateTime createdAt;
}