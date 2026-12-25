package com.krikbuzz.live.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** The local launcher requests a graceful close without exposing a shutdown endpoint. */
@Component
@Profile("local-dev")
class LocalShutdown {
    private final Path signal;

    LocalShutdown(@Value("${krikbuzz.stop-file}") String stopFile) {
        signal = Path.of(stopFile);
    }

    @EventListener
    void watchForStop(ApplicationReadyEvent event) {
        var context = event.getApplicationContext();
        Thread.ofPlatform().daemon(true).name("local-stop").start(() -> {
            try {
                while (context.isActive() && !Files.exists(signal)) {
                    Thread.sleep(Duration.ofSeconds(1));
                }
                if (context.isActive()) {
                    context.close();
                    // End the local JVM even if a library still owns a non-daemon thread.
                    System.exit(0);
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
    }
}
