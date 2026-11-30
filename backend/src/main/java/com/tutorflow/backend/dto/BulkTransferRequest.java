package com.tutorflow.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class BulkTransferRequest {

    @NotNull(message = "Source branch ID is mandatory")
    private Long fromBranchId;

    @NotNull(message = "Destination branch ID is mandatory")
    private Long toBranchId;

    @Size(max = 500, message = "Transfer reason must be at most 500 characters")
    private String reason;
}
