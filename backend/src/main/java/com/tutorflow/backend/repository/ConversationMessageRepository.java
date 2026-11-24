package com.tutorflow.backend.repository;

import com.tutorflow.backend.entity.ConversationMessage;
import com.tutorflow.backend.entity.MessageRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConversationMessageRepository extends JpaRepository<ConversationMessage, Long> {
    List<ConversationMessage> findByConversationIdOrderByIdAsc(Long conversationId);
    Optional<ConversationMessage> findFirstByConversationIdAndClientMessageId(Long conversationId, String clientMessageId);
    Optional<ConversationMessage> findFirstByConversationIdAndIdGreaterThanAndRoleOrderByIdAsc(
            Long conversationId, Long id, MessageRole role);
    Optional<ConversationMessage> findFirstByConversationIdOrderByIdDesc(Long conversationId);
}
