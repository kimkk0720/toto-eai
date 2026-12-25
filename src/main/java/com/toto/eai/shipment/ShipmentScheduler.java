package com.toto.eai.shipment;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty("app.shipment.enabled")
public class ShipmentScheduler {
    private final ShipmentService service;

    public ShipmentScheduler(ShipmentService service) {
        this.service = service;
    }

    /** fixedDelay라서 이전 실행이 길어져도 겹쳐 돌지 않는다 */
    @Scheduled(initialDelayString = "${app.shipment.initial-delay}",
            fixedDelayString = "${app.shipment.interval}")
    public void run() {
        service.sendPending();
    }
}
