package com.nortcali.api.service.impl;

import com.nortcali.api.dto.request.SalesGoalsRequest;
import com.nortcali.api.dto.response.SalesGoalResponse;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.entity.RestaurantSalesGoal;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.repository.RestaurantSalesGoalRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SalesGoalServiceImplTest {

    @Mock RestaurantSalesGoalRepository goalRepo;
    @Mock RestaurantRepository restaurantRepo;

    @InjectMocks SalesGoalServiceImpl service;

    private Restaurant restaurant() {
        Restaurant r = new Restaurant();
        r.setId(1L);
        return r;
    }

    private RestaurantSalesGoal goal(Restaurant r, int day, String amount) {
        RestaurantSalesGoal g = new RestaurantSalesGoal(r, day, new BigDecimal(amount));
        g.setId((long) day + 100);
        return g;
    }

    private SalesGoalsRequest.DayGoal day(int dow, String amount) {
        SalesGoalsRequest.DayGoal d = new SalesGoalsRequest.DayGoal();
        d.setDayOfWeek(dow);
        d.setGoalAmount(amount == null ? null : new BigDecimal(amount));
        return d;
    }

    @Test
    void getByRestaurant_alwaysReturnsSevenDays_withNullWhereNoGoal() {
        Restaurant r = restaurant();
        when(restaurantRepo.findById(1L)).thenReturn(Optional.of(r));
        when(goalRepo.findByRestaurantId(1L)).thenReturn(List.of(goal(r, 0, "4000.00"), goal(r, 1, "0.00")));

        List<SalesGoalResponse> week = service.getByRestaurant(1L);

        assertThat(week).hasSize(7);
        assertThat(week).extracting(SalesGoalResponse::dayOfWeek).containsExactly(0, 1, 2, 3, 4, 5, 6);
        assertThat(week.get(0).goalAmount()).isEqualByComparingTo("4000");
        assertThat(week.get(1).goalAmount()).isEqualByComparingTo("0");   // cerrado
        assertThat(week.get(2).goalAmount()).isNull();                     // sin meta
    }

    @Test
    void getByRestaurant_unknownRestaurant_throwsNotFound() {
        when(restaurantRepo.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getByRestaurant(9L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void replace_updatesExisting_createsNew_andDeletesDaysLeftWithoutGoal() {
        Restaurant r = restaurant();
        RestaurantSalesGoal sunday = goal(r, 0, "4000.00");
        RestaurantSalesGoal monday = goal(r, 1, "0.00");
        when(restaurantRepo.findById(1L)).thenReturn(Optional.of(r));
        when(goalRepo.findByRestaurantId(1L)).thenReturn(new ArrayList<>(List.of(sunday, monday)));

        SalesGoalsRequest req = new SalesGoalsRequest();
        req.setGoals(List.of(day(0, "5000.00"), day(1, null), day(2, "2500.00")));

        service.replace(1L, req);

        assertThat(sunday.getGoalAmount()).isEqualByComparingTo("5000");  // actualizado en sitio
        verify(goalRepo).save(sunday);
        verify(goalRepo).delete(monday);                                   // null → sin meta

        ArgumentCaptor<RestaurantSalesGoal> captor = ArgumentCaptor.forClass(RestaurantSalesGoal.class);
        verify(goalRepo, times(2)).save(captor.capture());
        RestaurantSalesGoal created = captor.getAllValues().stream()
                .filter(g -> g.getDayOfWeek() == 2).findFirst().orElseThrow();
        assertThat(created.getGoalAmount()).isEqualByComparingTo("2500");
        assertThat(created.getRestaurant()).isSameAs(r);
    }

    @Test
    void replace_duplicatedDay_isRejected() {
        when(restaurantRepo.findById(1L)).thenReturn(Optional.of(restaurant()));

        SalesGoalsRequest req = new SalesGoalsRequest();
        req.setGoals(List.of(day(3, "100.00"), day(3, "200.00")));

        assertThatThrownBy(() -> service.replace(1L, req)).isInstanceOf(BusinessRuleException.class);
        verify(goalRepo, never()).save(any());
        verify(goalRepo, never()).delete(any());
    }
}
