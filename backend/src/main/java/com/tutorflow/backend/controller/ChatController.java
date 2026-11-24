package com.tutorflow.backend.controller;

import com.tutorflow.backend.ai.AiIntentService;
import com.tutorflow.backend.chat.ChatService;
import com.tutorflow.backend.dto.ChatStatusDTO;
import com.tutorflow.backend.dto.ConversationDTO;
import com.tutorflow.backend.dto.CreateConversationRequest;
import com.tutorflow.backend.dto.MessageDTO;
import com.tutorflow.backend.dto.SendMessageRequest;
import com.tutorflow.backend.dto.SendMessageResponse;
import com.tutorflow.backend.entity.Teacher;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final AiIntentService aiIntentService;

    @GetMapping("/status")
    public ResponseEntity<ChatStatusDTO> status() {
        return ResponseEntity.ok(aiIntentService.status());
    }

    @PostMapping("/conversations")
    public ResponseEntity<ConversationDTO> createConversation(
            @RequestBody(required = false) CreateConversationRequest request,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(chatService.createConversation(teacher, request));
    }

    @GetMapping("/conversations")
    public ResponseEntity<List<ConversationDTO>> listConversations(@AuthenticationPrincipal Teacher teacher) {
        return ResponseEntity.ok(chatService.listConversations(teacher));
    }

    @GetMapping("/conversations/{id}/messages")
    public ResponseEntity<List<MessageDTO>> getMessages(
            @PathVariable Long id,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(chatService.getMessages(id, teacher));
    }

    @PostMapping("/conversations/{id}/messages")
    public ResponseEntity<SendMessageResponse> sendMessage(
            @PathVariable Long id,
            @Valid @RequestBody SendMessageRequest request,
            @AuthenticationPrincipal Teacher teacher
    ) {
        return ResponseEntity.ok(chatService.sendMessage(id, request, teacher));
    }
}
