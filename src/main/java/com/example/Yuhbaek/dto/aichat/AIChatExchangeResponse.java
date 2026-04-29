package com.example.Yuhbaek.dto.aichat;

import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AIChatExchangeResponse {
    private AIChatMessageResponse userMessage;
    private AIChatMessageResponse aiMessage;
    private boolean finished;
}