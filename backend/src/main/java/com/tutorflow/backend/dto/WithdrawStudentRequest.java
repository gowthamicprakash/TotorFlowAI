package com.tutorflow.backend.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class WithdrawStudentRequest {

    private LocalDate withdrawalDate;

    @Size(max = 500, message = "Withdrawal reason must be at most 500 characters")
    private String reason;
}
