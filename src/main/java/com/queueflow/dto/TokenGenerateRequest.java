package com.queueflow.dto;

import com.queueflow.enums.PriorityType;
import jakarta.validation.constraints.NotNull;

public record TokenGenerateRequest(
        @NotNull(message = "Service is required")
        Long serviceId,

        @NotNull(message = "Priority is required")
        PriorityType priorityType
) {}
