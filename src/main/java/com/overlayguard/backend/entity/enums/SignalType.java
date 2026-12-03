package com.overlayguard.backend.entity.enums;

/**
 * First-party page-integrity signal categories collected within the exam viewport.
 * Never includes screenshots, keystrokes, clipboard, browsing history, OS, or extension data.
 */
public enum SignalType {
    DOM_OVERLAY_DETECTED,
    Z_INDEX_ANOMALY,
    IFRAME_INJECTION,
    MUTATION_ANOMALY,
    VISIBILITY_CHANGE,
    FOCUS_LOSS,
    FULLSCREEN_EXIT,
    VIEWPORT_ANOMALY,
    POINTER_INTERCEPTION,
    OTHER
}
