package com.tutorflow.backend.repository;

import com.tutorflow.backend.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    List<Conversation> findByTeacherIdOrderByUpdatedAtDesc(Long teacherId);
    Optional<Conversation> findByIdAndTeacherId(Long id, Long teacherId);
}
