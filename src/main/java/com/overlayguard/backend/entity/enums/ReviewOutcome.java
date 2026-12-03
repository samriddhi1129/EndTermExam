package com.overlayguard.backend.entity.enums;

/**
 * Outcome recorded by an authorized proctor or admin after reviewing a flag.
 */
public enum ReviewOutcome {
    NO_ISSUE_FOUND,
    FALSE_POSITIVE,
    REQUIRES_FOLLOW_UP,
    CONFIRMED_OVERLAY_CUE,
    INCONCLUSIVE
}
