package com.twobingo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Starts the automatic cleanup (TB-16) every night, and when the application starts: on a host that stops when
 * nobody plays (Cloud Run), the application may never run at the hour of the job.
 */
@Component
public class CleanupScheduler {

    private static final Logger logger = LoggerFactory.getLogger(CleanupScheduler.class);

    private final CleanupService cleanupService;

    public CleanupScheduler(CleanupService cleanupService) {
        this.cleanupService = cleanupService;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 0 4 * * *")
    public void cleanUp() {
        try {
            cleanupService.runAutomatically();
        } catch (RuntimeException e) {
            // a problem of the cleanup must not stop the application
            logger.error("The automatic cleanup failed", e);
        }
    }
}
