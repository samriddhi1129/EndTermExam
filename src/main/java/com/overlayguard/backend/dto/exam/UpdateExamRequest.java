package com.overlayguard.backend.dto.exam;

import com.overlayguard.backend.entity.enums.ExamStatus;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record UpdateExamRequest(
    @Size(min = 1, max = 200, message = "Title must be between 1 and 200 characters")
    String title,

    @Size(max = 2000, message = "Description must not exceed 2000 characters")
    String description,

    Instant startTime,

    Instant endTime,

    @Positive(message = "duration must be greater than 0")
    Integer duration,

    ExamStatus status,

    Set<UUID> proctorIds
) {}
