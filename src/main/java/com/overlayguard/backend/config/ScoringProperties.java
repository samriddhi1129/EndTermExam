package com.overlayguard.backend.config;

import com.overlayguard.backend.entity.enums.SignalType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configurable server-side signal scoring weights, batch limits, and severity thresholds.
 */
@Validated
@ConfigurationProperties(prefix = "app.scoring")
public class ScoringProperties {

    @Min(1)
    @Max(500)
    private int maxBatchSize = 50;

    private Map<SignalType, Double> signalScores = defaultScores();

    private Thresholds thresholds = new Thresholds();

    private static Map<SignalType, Double> defaultScores() {
        Map<SignalType, Double> map = new EnumMap<>(SignalType.class);
        map.put(SignalType.VISIBILITY_HIDDEN, 10.0);
        map.put(SignalType.VISIBILITY_CHANGE, 10.0);
        map.put(SignalType.VISIBILITY_VISIBLE, 0.0);
        map.put(SignalType.BENIGN_DOM_UPDATE, 0.0);
        map.put(SignalType.UNEXPECTED_OVERLAY, 50.0);
        map.put(SignalType.DOM_OVERLAY_DETECTED, 50.0);
        map.put(SignalType.Z_INDEX_ANOMALY, 35.0);
        map.put(SignalType.IFRAME_INJECTION, 45.0);
        map.put(SignalType.MUTATION_ANOMALY, 25.0);
        map.put(SignalType.SUSPICIOUS_DOM_MUTATION, 30.0);
        map.put(SignalType.POINTER_INTERCEPTION, 40.0);
        map.put(SignalType.FOCUS_LOSS, 10.0);
        map.put(SignalType.FULLSCREEN_EXIT, 20.0);
        map.put(SignalType.VIEWPORT_ANOMALY, 25.0);
        map.put(SignalType.OTHER, 5.0);
        return map;
    }

    public int getMaxBatchSize() {
        return maxBatchSize;
    }

    public void setMaxBatchSize(int maxBatchSize) {
        this.maxBatchSize = maxBatchSize;
    }

    public Map<SignalType, Double> getSignalScores() {
        return signalScores;
    }

    public void setSignalScores(Map<SignalType, Double> signalScores) {
        if (signalScores != null && !signalScores.isEmpty()) {
            this.signalScores = new EnumMap<>(defaultScores());
            this.signalScores.putAll(signalScores);
        }
    }

    public Thresholds getThresholds() {
        return thresholds;
    }

    public void setThresholds(Thresholds thresholds) {
        this.thresholds = thresholds;
    }

    public static class Thresholds {
        private double flagCreation = 50.0;
        private double medium = 25.0;
        private double high = 50.0;
        private double critical = 100.0;

        public double getFlagCreation() {
            return flagCreation;
        }

        public void setFlagCreation(double flagCreation) {
            this.flagCreation = flagCreation;
        }

        public double getMedium() {
            return medium;
        }

        public void setMedium(double medium) {
            this.medium = medium;
        }

        public double getHigh() {
            return high;
        }

        public void setHigh(double high) {
            this.high = high;
        }

        public double getCritical() {
            return critical;
        }

        public void setCritical(double critical) {
            this.critical = critical;
        }
    }
}
