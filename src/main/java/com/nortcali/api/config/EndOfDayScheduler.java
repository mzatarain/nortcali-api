package com.nortcali.api.config;

import com.nortcali.api.dto.response.CloseDayResponse;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.service.OrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

/**
 * Cierra las órdenes abiertas de cada restaurante al final de SU día local.
 *
 * La JVM corre en UTC, así que un cron fijo ("23:55") se ejecutaba a las 23:55 UTC
 * = 15:55/16:55 en Mexicali, cerrando órdenes en pleno servicio. Ahora el job corre
 * cada 5 minutos y solo cierra los restaurantes cuya hora local está en la ventana
 * [23:55, 24:00). Con offsets múltiplos de 15 min, cada restaurante cae en esa
 * ventana exactamente una vez por día.
 */
@Component
@Slf4j
public class EndOfDayScheduler {

    static final LocalTime CLOSE_TIME = LocalTime.of(23, 55);

    private final RestaurantRepository restaurantRepo;
    private final OrderService orderService;

    public EndOfDayScheduler(RestaurantRepository restaurantRepo, OrderService orderService) {
        this.restaurantRepo = restaurantRepo;
        this.orderService = orderService;
    }

    @Scheduled(cron = "0 */5 * * * *")
    public void closeAllRestaurantsDay() {
        closeRestaurantsAt(Instant.now());
    }

    /** Separado del @Scheduled para poder probarlo con una hora fija. */
    void closeRestaurantsAt(Instant now) {
        List<Restaurant> restaurants = restaurantRepo.findByIsActiveTrue();
        int processed = 0;
        int totalClosed = 0;

        for (Restaurant restaurant : restaurants) {
            try {
                LocalTime localTime = now.atZone(ZoneId.of(restaurant.getTimezone())).toLocalTime();
                if (localTime.isBefore(CLOSE_TIME)) {
                    continue;
                }
                CloseDayResponse result = orderService.closeDayAutomatically(restaurant.getId());
                processed++;
                totalClosed += result.closedCount();
            } catch (Exception e) {
                log.error("[EndOfDay] Error procesando restaurante {}: {}", restaurant.getId(), e.getMessage(), e);
            }
        }

        if (processed > 0) {
            log.info("[EndOfDay] Procesados {} restaurantes. Órdenes cerradas: {} en total.",
                    processed, totalClosed);
        }
    }
}
