package com.nortcali.api.config;

import com.nortcali.api.dto.response.CloseDayResponse;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.service.OrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EndOfDaySchedulerTest {

    @Mock RestaurantRepository restaurantRepo;
    @Mock OrderService orderService;

    @InjectMocks
    EndOfDayScheduler scheduler;

    private Restaurant restaurant(Long id, String timezone) {
        Restaurant r = new Restaurant();
        r.setId(id);
        r.setTimezone(timezone);
        return r;
    }

    @Test
    void doesNotCloseAt2355Utc_whichIsAfternoonInMexicali() {
        // Bug original: 23:55 UTC = 15:55 PST en Mexicali → cerraba órdenes en pleno servicio
        when(restaurantRepo.findByIsActiveTrue()).thenReturn(List.of(restaurant(1L, "America/Tijuana")));

        scheduler.closeRestaurantsAt(Instant.parse("2026-11-07T23:55:00Z"));

        verify(orderService, never()).closeDayAutomatically(anyLong());
    }

    @Test
    void closesAt2355LocalTime_inWinter() {
        // 23:55 PST (UTC-8) = 07:55 UTC del día siguiente
        when(restaurantRepo.findByIsActiveTrue()).thenReturn(List.of(restaurant(1L, "America/Tijuana")));
        when(orderService.closeDayAutomatically(1L)).thenReturn(new CloseDayResponse(2));

        scheduler.closeRestaurantsAt(Instant.parse("2026-11-08T07:55:00Z"));

        verify(orderService).closeDayAutomatically(1L);
    }

    @Test
    void closesAt2355LocalTime_inSummer() {
        // 23:55 PDT (UTC-7) = 06:55 UTC del día siguiente
        when(restaurantRepo.findByIsActiveTrue()).thenReturn(List.of(restaurant(1L, "America/Tijuana")));
        when(orderService.closeDayAutomatically(1L)).thenReturn(new CloseDayResponse(0));

        scheduler.closeRestaurantsAt(Instant.parse("2026-07-15T06:55:00Z"));

        verify(orderService).closeDayAutomatically(1L);
    }

    @Test
    void eachRestaurantClosesOnlyAtItsOwnLocalTime() {
        Restaurant mexicali = restaurant(1L, "America/Tijuana");
        Restaurant cdmx = restaurant(2L, "America/Mexico_City");
        when(restaurantRepo.findByIsActiveTrue()).thenReturn(List.of(mexicali, cdmx));
        when(orderService.closeDayAutomatically(2L)).thenReturn(new CloseDayResponse(1));

        // 05:55 UTC = 23:55 en CDMX (UTC-6) y 21:55 en Mexicali (PST)
        scheduler.closeRestaurantsAt(Instant.parse("2026-11-08T05:55:00Z"));

        verify(orderService).closeDayAutomatically(2L);
        verify(orderService, never()).closeDayAutomatically(1L);
    }

    @Test
    void ticksBeforeAndAfterTheWindowDoNotClose() {
        when(restaurantRepo.findByIsActiveTrue()).thenReturn(List.of(restaurant(1L, "America/Tijuana")));

        scheduler.closeRestaurantsAt(Instant.parse("2026-11-08T07:50:00Z")); // 23:50 local
        scheduler.closeRestaurantsAt(Instant.parse("2026-11-08T08:00:00Z")); // 00:00 local

        verify(orderService, never()).closeDayAutomatically(anyLong());
    }

    @Test
    void errorInOneRestaurantDoesNotStopTheOthers() {
        Restaurant broken = restaurant(1L, "Zona/Invalida");
        Restaurant ok = restaurant(2L, "America/Tijuana");
        when(restaurantRepo.findByIsActiveTrue()).thenReturn(List.of(broken, ok));
        when(orderService.closeDayAutomatically(2L)).thenReturn(new CloseDayResponse(0));

        scheduler.closeRestaurantsAt(Instant.parse("2026-11-08T07:55:00Z"));

        verify(orderService).closeDayAutomatically(2L);
    }
}
