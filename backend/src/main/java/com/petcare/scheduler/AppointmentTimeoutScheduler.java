package com.petcare.scheduler;

import com.petcare.service.AppointmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AppointmentTimeoutScheduler {

    private final AppointmentService appointmentService;

    @Scheduled(fixedDelay = 60_000)
    public void releaseExpiredPendingOrders() {
        try {
            int released = appointmentService.releaseExpiredPendingOrders();
            if (released > 0) {
                log.info("Released {} expired PENDING_PAY appointment(s)", released);
            }
        } catch (Exception ex) {
            log.error("Failed to release expired PENDING_PAY appointments", ex);
        }
    }
}
