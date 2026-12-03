package com.overlayguard.backend.entity.enums;

/**
 * First-party page-integrity signal categories collected within the exam viewport.
 * Never includes screenshots, keystrokes, clipboard, browsing history, OS, or extension data.
 */
public enum SignalType {
    DOM_OVERLAY_DETECTED,
    UNEXPECTED_OVERLAY,
    Z_INDEX_ANOMALY,
    IFRAME_INJECTION,
    MUTATION_ANOMALY,
    SUSPICIOUS_DOM_MUTATION,
    BENIGN_DOM_UPDATE,
    VISIBILITY_CHANGE,
    VISIBILITY_HIDDEN,
    VISIBILITY_VISIBLE,
    FOCUS_LOSS,
    FULLSCREEN_EXIT,
    VIEWPORT_ANOMALY,
    POINTER_INTERCEPTION,
    OTHER
}
