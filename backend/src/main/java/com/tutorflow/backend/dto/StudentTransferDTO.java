package com.tutorflow.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class StudentTransferDTO {
    private Long id;
    private Long studentId;
    private String studentName;
    private Long previousBranchId;
    private String previousBranchName;
    private Long newBranchId;
    private String newBranchName;
    private LocalDateTime transferDate;
    private String reason;
    private String performedBy;
}
