package com.tutorflow.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "students")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Teacher teacher;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "batch_id")
    private Batch batch;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String contactNumber;

    private String parentOrGuardianName;

    private String email;

    @Column(length = 32)
    private String gender;

    @Column(length = 500)
    private String address;

    private Integer age;

    private LocalDate dateOfBirth;

    private LocalDate joiningDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    @Builder.Default
    private StudentStatus status = StudentStatus.ACTIVE;

    private LocalDateTime withdrawnAt;

    @Column(length = 500)
    private String withdrawalReason;

    @Builder.Default
    private Boolean active = true;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    void syncLifecycleState() {
        if (status == null) {
            status = Boolean.FALSE.equals(active) ? StudentStatus.WITHDRAWN : StudentStatus.ACTIVE;
        }
        active = status == StudentStatus.ACTIVE;
        if (status == StudentStatus.ACTIVE) {
            withdrawnAt = null;
            withdrawalReason = null;
        } else if (withdrawnAt == null) {
            withdrawnAt = LocalDateTime.now();
        }
    }
}

