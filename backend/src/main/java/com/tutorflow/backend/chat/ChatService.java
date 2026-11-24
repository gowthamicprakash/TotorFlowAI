package com.tutorflow.backend.chat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutorflow.backend.dto.ConversationDTO;
import com.tutorflow.backend.dto.CreateConversationRequest;
import com.tutorflow.backend.dto.MessageDTO;
import com.tutorflow.backend.dto.SendMessageRequest;
import com.tutorflow.backend.dto.SendMessageResponse;
import com.tutorflow.backend.entity.Conversation;
import com.tutorflow.backend.entity.ConversationMessage;
import com.tutorflow.backend.entity.MessageRole;
import com.tutorflow.backend.entity.Teacher;
import com.tutorflow.backend.exception.AiUnavailableException;
import com.tutorflow.backend.exception.ResourceNotFoundException;
import com.tutorflow.backend.repository.ConversationMessageRepository;
import com.tutorflow.backend.repository.ConversationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatService {

    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final ChatOrchestrator orchestrator;
    private final ObjectMapper objectMapper;

    @Transactional
    public ConversationDTO createConversation(Teacher teacher, CreateConversationRequest request) {
        String requestedTitle = request == null ? null : blankToNull(request.getTitle());
        Conversation conversation = Conversation.builder()
                .teacher(teacher)
                .title(requestedTitle == null ? "New conversation" : requestedTitle)
                .build();
        Conversation saved = conversationRepository.save(conversation);
        log.info("event=conversation_created conversationId={} teacherId={}", saved.getId(), teacher.getId());
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<ConversationDTO> listConversations(Teacher teacher) {
        return conversationRepository.findByTeacherIdOrderByUpdatedAtDesc(teacher.getId())
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MessageDTO> getMessages(Long conversationId, Teacher teacher) {
        Conversation conversation = findOwnedConversation(conversationId, teacher);
        return messageRepository.findByConversationIdOrderByIdAsc(conversation.getId())
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public SendMessageResponse sendMessage(Long conversationId, SendMessageRequest request, Teacher teacher) {
        Conversation conversation = findOwnedConversation(conversationId, teacher);
        String content = request.getContent().trim();
        String clientMessageId = blankToNull(request.getClientMessageId());

        ConversationMessage userMessage = null;
        if (clientMessageId != null) {
            Optional<ConversationMessage> existing = messageRepository
                    .findFirstByConversationIdAndClientMessageId(conversation.getId(), clientMessageId);
            if (existing.isPresent()) {
                userMessage = existing.get();
                Optional<ConversationMessage> savedReply = messageRepository
                        .findFirstByConversationIdAndIdGreaterThanAndRoleOrderByIdAsc(
                                conversation.getId(), userMessage.getId(), MessageRole.ASSISTANT);
                if (savedReply.isPresent()) {
                    return SendMessageResponse.builder()
                            .userMessage(toDto(userMessage))
                            .assistantMessage(toDto(savedReply.get()))
                            .outcome(outcomeOf(savedReply.get()))
                            .build();
                }
            }
        }

        if (userMessage == null) {
            userMessage = messageRepository.save(ConversationMessage.builder()
                    .conversation(conversation)
                    .role(MessageRole.USER)
                    .content(content)
                    .clientMessageId(clientMessageId)
                    .build());
        }

        AssistantReply reply = process(conversation, teacher, content);

        Map<String, Object> metadata = new LinkedHashMap<>(reply.metadata());
        metadata.put("outcome", reply.outcome().name());

        ConversationMessage assistantMessage = messageRepository.save(ConversationMessage.builder()
                .conversation(conversation)
                .role(MessageRole.ASSISTANT)
                .content(reply.content())
                .metadataJson(writeMetadata(metadata))
                .build());

        updateConversation(conversation, content);

        return SendMessageResponse.builder()
                .userMessage(toDto(userMessage))
                .assistantMessage(toDto(assistantMessage))
                .outcome(reply.outcome().name())
                .build();
    }

    private AssistantReply process(Conversation conversation, Teacher teacher, String content) {
        try {
            return orchestrator.handle(conversation, teacher, content);
        } catch (AiUnavailableException ex) {
            log.warn("event=chat_ai_unavailable conversationId={} teacherId={}",
                    conversation.getId(), teacher.getId());
            return new AssistantReply(ex.getMessage(), ChatOutcome.FAILED, Map.of("intent", "UNAVAILABLE"));
        } catch (Exception ex) {
            log.error("event=chat_processing_failed conversationId={} teacherId={}",
                    conversation.getId(), teacher.getId(), ex);
            return new AssistantReply("I couldn't process that request, so nothing was changed. Please try again.",
                    ChatOutcome.FAILED, Map.of());
        }
    }

    private void updateConversation(Conversation conversation, String latestContent) {
        if (conversation.getTitle() == null || conversation.getTitle().isBlank()
                || "New conversation".equals(conversation.getTitle())) {
            conversation.setTitle(truncate(latestContent, 80));
        }
        conversation.setUpdatedAt(LocalDateTime.now());
        conversationRepository.save(conversation);
    }

    private Conversation findOwnedConversation(Long conversationId, Teacher teacher) {
        return conversationRepository.findByIdAndTeacherId(conversationId, teacher.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Conversation not found with id: " + conversationId));
    }

    private ConversationDTO toDto(Conversation conversation) {
        return ConversationDTO.builder()
                .id(conversation.getId())
                .title(conversation.getTitle())
                .createdAt(conversation.getCreatedAt())
                .updatedAt(conversation.getUpdatedAt())
                .build();
    }

    private MessageDTO toDto(ConversationMessage message) {
        return MessageDTO.builder()
                .id(message.getId())
                .role(message.getRole().name())
                .content(message.getContent())
                .createdAt(message.getCreatedAt())
                .metadata(readMetadata(message.getMetadataJson()))
                .clientMessageId(message.getClientMessageId())
                .build();
    }

    private String outcomeOf(ConversationMessage message) {
        Object outcome = readMetadata(message.getMetadataJson()).get("outcome");
        return outcome == null ? ChatOutcome.INFO.name() : outcome.toString();
    }

    private Map<String, Object> readMetadata(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception ex) {
            log.warn("event=message_metadata_unreadable");
            return new LinkedHashMap<>();
        }
    }

    private String writeMetadata(Map<String, Object> metadata) {
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (Exception ex) {
            log.warn("event=message_metadata_unwritable");
            return "{}";
        }
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
