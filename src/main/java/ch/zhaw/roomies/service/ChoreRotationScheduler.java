package ch.zhaw.roomies.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import ch.zhaw.roomies.config.ChoreRotationConfiguration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "roomies.chore-rotation.scheduling-enabled", havingValue = "true", matchIfMissing = true)
public class ChoreRotationScheduler {
    private final ChoreRotationService choreRotationService;

    @Scheduled(cron = "0 0 0 * * *", zone = ChoreRotationConfiguration.TIME_ZONE)
    @EventListener(ApplicationReadyEvent.class)
    public void processDueRotations() {
        try {
            choreRotationService.processDueRotations();
        } catch (RuntimeException e) {
            log.error("Could not load due chore rotations. They will be retried on the next run.", e);
        }
    }
}
