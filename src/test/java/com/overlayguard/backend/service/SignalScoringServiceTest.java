package com.overlayguard.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.overlayguard.backend.config.ScoringProperties;
import com.overlayguard.backend.entity.enums.Severity;
import com.overlayguard.backend.entity.enums.SignalType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignalScoringServiceTest {

    private SignalScoringService scoringService;

    @BeforeEach
    void setUp() {
        ScoringProperties properties = new ScoringProperties();
        scoringService = new SignalScoringService(properties);
    }

    @Test
    void shouldScoreSignalTypesAccordingToConfiguration() {
        assertThat(scoringService.scoreFor(SignalType.VISIBILITY_HIDDEN)).isEqualTo(10.0);
        assertThat(scoringService.scoreFor(SignalType.UNEXPECTED_OVERLAY)).isEqualTo(50.0);
        assertThat(scoringService.scoreFor(SignalType.BENIGN_DOM_UPDATE)).isEqualTo(0.0);
        assertThat(scoringService.scoreFor(SignalType.VISIBILITY_VISIBLE)).isEqualTo(0.0);
    }

    @Test
    void shouldClassifySeverityAcrossConfiguredThresholds() {
        assertThat(scoringService.classifySeverity(10.0)).isEqualTo(Severity.LOW);
        assertThat(scoringService.classifySeverity(25.0)).isEqualTo(Severity.MEDIUM);
        assertThat(scoringService.classifySeverity(50.0)).isEqualTo(Severity.HIGH);
        assertThat(scoringService.classifySeverity(100.0)).isEqualTo(Severity.CRITICAL);

        assertThat(scoringService.crossesFlagThreshold(49.9)).isFalse();
        assertThat(scoringService.crossesFlagThreshold(50.0)).isTrue();
    }
}
