package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.nomd.domain.service.RecipeChatService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Moves the photos of the conversations to the trash once they are {@link RecipeChatService#PHOTO_DAYS} days old: soon after
 * the server starts, then every day.
 */
public class ChatPhotoExpiry implements ApplicationListener<ContextRefreshedEvent>, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(ChatPhotoExpiry.class);

    private static final int FIRST_MINUTES = 5;

    @Autowired
    private RecipeChatService recipeChatService;

    private ScheduledExecutorService executor;

    @Override
    public synchronized void onApplicationEvent(ContextRefreshedEvent event) {
        if (executor != null) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "chat-photo-expiry");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(this::expire, FIRST_MINUTES, TimeUnit.DAYS.toMinutes(1), TimeUnit.MINUTES);
    }

    private void expire() {
        try {
            int moved = recipeChatService.trashPhotos(Instant.now().minus(Duration.ofDays(RecipeChatService.PHOTO_DAYS)));
            if (moved > 0) {
                log.info("{} photos of conversations moved to the trash", moved);
            }
        } catch (Exception e) {
            // tried again tomorrow
            log.warn("The old photos of the conversations were not moved to the trash", e);
        }
    }

    @Override
    public synchronized void destroy() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }
}
