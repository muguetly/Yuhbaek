package com.example.Yuhbaek.dto.aichat;

import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AIChatMessageCreateRequest {
    private String content;
}