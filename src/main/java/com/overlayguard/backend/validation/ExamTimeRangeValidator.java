package com.overlayguard.backend.validation;

import com.overlayguard.backend.dto.exam.CreateExamRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ExamTimeRangeValidator implements ConstraintValidator<ValidExamTimeRange, CreateExamRequest> {

    @Override
    public boolean isValid(CreateExamRequest value, ConstraintValidatorContext context) {
        if (value == null || value.startTime() == null || value.endTime() == null) {
            return true;
        }
        return value.endTime().isAfter(value.startTime());
    }
}
