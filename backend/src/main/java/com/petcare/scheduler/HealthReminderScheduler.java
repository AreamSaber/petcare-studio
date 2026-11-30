package com.petcare.scheduler;

import com.petcare.service.HealthRecordService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class HealthReminderScheduler {

    private final HealthRecordService healthRecordService;

    @Scheduled(cron = "0 0 8 * * ?", zone = "Asia/Shanghai")
    public void scheduledDailyScan() {
        runSweep("DAILY_0800");
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        runSweep("STARTUP_RECOVERY");
    }

    public int runSweep(String trigger) {
        try {
            int dispatched = healthRecordService.scanAndDispatchReminders();
            log.info("Health reminder sweep [{}] finished, notifications dispatched: {}", trigger, dispatched);
            return dispatched;
        } catch (Exception ex) {
            log.warn("Health reminder sweep [{}] skipped due to error: {}", trigger, ex.getMessage());
            return 0;
        }
    }
}
