package com.overlayguard.backend.entity.enums;

/**
 * Review status for a detection flag. Flags represent review cues, never automated verdicts.
 */
public enum FlagStatus {
    OPEN,
    UNDER_REVIEW,
    DISMISSED,
    CONFIRMED_CUE,
    ESCALATED
}
