package com.overlayguard.backend.service;

import com.overlayguard.backend.config.ScoringProperties;
import com.overlayguard.backend.entity.enums.Severity;
import com.overlayguard.backend.entity.enums.SignalType;
import org.springframework.stereotype.Service;

/**
 * Pure server-side scoring and severity classification engine.
 * Never trusts client-supplied scores or severities.
 */
@Service
public class SignalScoringService {

    private final ScoringProperties properties;

    public SignalScoringService(ScoringProperties properties) {
        this.properties = properties;
    }

    public double scoreFor(SignalType signalType) {
        if (signalType == null) {
            return 0.0;
        }
        return Math.max(0.0, properties.getSignalScores().getOrDefault(signalType, 0.0));
    }

    public Severity classifySeverity(double score) {
        ScoringProperties.Thresholds t = properties.getThresholds();
        if (score >= t.getCritical()) {
            return Severity.CRITICAL;
        }
        if (score >= t.getHigh()) {
            return Severity.HIGH;
        }
        if (score >= t.getMedium()) {
            return Severity.MEDIUM;
        }
        return Severity.LOW;
    }

    public boolean crossesFlagThreshold(double cumulativeScore) {
        return cumulativeScore >= properties.getThresholds().getFlagCreation();
    }
}
