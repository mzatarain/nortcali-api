package com.nortcali.api.repository;

import com.nortcali.api.entity.RestaurantSalesGoal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RestaurantSalesGoalRepository extends JpaRepository<RestaurantSalesGoal, Long> {

    List<RestaurantSalesGoal> findByRestaurantId(Long restaurantId);
}
