package com.overlayguard.backend.service;

import com.overlayguard.backend.dto.flag.FlagBroadcastEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Broadcasts flag review-cue updates to /topic/exams/{examId}/flags after transaction commit.
 */
@Service
public class FlagEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(FlagEventPublisher.class);

    private final SimpMessagingTemplate messagingTemplate;

    public FlagEventPublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void publishFlagEvent(FlagBroadcastEvent event) {
        String destination = "/topic/exams/" + event.examId() + "/flags";
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(destination, event);
                }
            });
        } else {
            send(destination, event);
        }
    }

    private void send(String destination, FlagBroadcastEvent event) {
        log.info(
            "Broadcasting flag review-cue event to {} (flagId={}, sessionId={}, score={}, severity={}, status={})",
            destination, event.flagId(), event.sessionId(), event.score(), event.severity(), event.status()
        );
        messagingTemplate.convertAndSend(destination, event);
    }
}
