package com.nortcali.api.service.impl;

import com.nortcali.api.dto.request.SalesGoalsRequest;
import com.nortcali.api.dto.response.SalesGoalResponse;
import com.nortcali.api.entity.Restaurant;
import com.nortcali.api.entity.RestaurantSalesGoal;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.repository.RestaurantSalesGoalRepository;
import com.nortcali.api.service.SalesGoalService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@Transactional
@Slf4j
public class SalesGoalServiceImpl implements SalesGoalService {

    private final RestaurantSalesGoalRepository goalRepo;
    private final RestaurantRepository restaurantRepo;

    public SalesGoalServiceImpl(RestaurantSalesGoalRepository goalRepo,
                                RestaurantRepository restaurantRepo) {
        this.goalRepo = goalRepo;
        this.restaurantRepo = restaurantRepo;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SalesGoalResponse> getByRestaurant(Long restaurantId) {
        findRestaurant(restaurantId);
        return toWeek(goalRepo.findByRestaurantId(restaurantId));
    }

    @Override
    public List<SalesGoalResponse> replace(Long restaurantId, SalesGoalsRequest request) {
        Restaurant restaurant = findRestaurant(restaurantId);

        Map<Integer, BigDecimal> requested = new HashMap<>();
        Set<Integer> seen = new HashSet<>();
        for (SalesGoalsRequest.DayGoal day : request.getGoals()) {
            if (!seen.add(day.getDayOfWeek())) {
                throw new BusinessRuleException("El día " + day.getDayOfWeek() + " viene repetido");
            }
            if (day.getGoalAmount() != null) {
                requested.put(day.getDayOfWeek(), day.getGoalAmount());
            }
        }

        // Actualiza en sitio los días existentes, borra los que quedaron sin meta y crea los nuevos
        List<RestaurantSalesGoal> existing = goalRepo.findByRestaurantId(restaurantId);
        Map<Integer, RestaurantSalesGoal> byDay = existing.stream()
                .collect(Collectors.toMap(RestaurantSalesGoal::getDayOfWeek, Function.identity()));

        for (RestaurantSalesGoal goal : existing) {
            BigDecimal amount = requested.get(goal.getDayOfWeek());
            if (amount == null) {
                goalRepo.delete(goal);
            } else {
                goal.setGoalAmount(amount);
                goalRepo.save(goal);
            }
        }
        requested.forEach((day, amount) -> {
            if (!byDay.containsKey(day)) {
                goalRepo.save(new RestaurantSalesGoal(restaurant, day, amount));
            }
        });

        log.info("[SalesGoals] Restaurante {}: metas actualizadas ({} días con meta)", restaurantId, requested.size());
        return toWeek(goalRepo.findByRestaurantId(restaurantId));
    }

    private Restaurant findRestaurant(Long restaurantId) {
        return restaurantRepo.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
    }

    /** Los 7 días en orden 0..6, con null donde no hay meta. */
    private static List<SalesGoalResponse> toWeek(List<RestaurantSalesGoal> goals) {
        Map<Integer, BigDecimal> byDay = goals.stream()
                .collect(Collectors.toMap(RestaurantSalesGoal::getDayOfWeek, RestaurantSalesGoal::getGoalAmount));
        return IntStream.rangeClosed(0, 6)
                .mapToObj(d -> new SalesGoalResponse(d, byDay.get(d)))
                .toList();
    }
}
