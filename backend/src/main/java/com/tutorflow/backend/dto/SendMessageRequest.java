package com.tutorflow.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SendMessageRequest {

    @NotBlank(message = "Message content is mandatory")
    @Size(max = 4000, message = "Message is too long")
    private String content;

    @Size(max = 128, message = "clientMessageId is too long")
    private String clientMessageId;
}
