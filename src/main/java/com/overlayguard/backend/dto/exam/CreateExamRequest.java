package com.overlayguard.backend.dto.exam;

import com.overlayguard.backend.entity.enums.ExamStatus;
import com.overlayguard.backend.validation.ValidExamTimeRange;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@ValidExamTimeRange
public record CreateExamRequest(
    @NotBlank(message = "Exam title is required")
    @Size(max = 200, message = "Title must not exceed 200 characters")
    String title,

    @Size(max = 2000, message = "Description must not exceed 2000 characters")
    String description,

    @NotNull(message = "startTime is required")
    Instant startTime,

    @NotNull(message = "endTime is required")
    Instant endTime,

    @NotNull(message = "duration (minutes) is required")
    @Positive(message = "duration must be greater than 0")
    Integer duration,

    ExamStatus status,

    Set<UUID> proctorIds
) {}
