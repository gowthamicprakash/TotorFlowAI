package com.tutorflow.backend.repository;

import com.tutorflow.backend.entity.PendingAction;
import com.tutorflow.backend.entity.PendingActionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface PendingActionRepository extends JpaRepository<PendingAction, Long> {
    Optional<PendingAction> findFirstByConversationIdAndTeacherIdAndStatusInOrderByIdDesc(
            Long conversationId, Long teacherId, Collection<PendingActionStatus> statuses);
}
