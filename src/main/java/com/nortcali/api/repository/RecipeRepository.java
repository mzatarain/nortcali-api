package com.nortcali.api.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.nortcali.api.entity.Recipe;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RecipeRepository extends JpaRepository<Recipe, Long> {

    Optional<Recipe> findByMenuItemIdAndVariantIdIsNullAndIsActiveTrue(Long menuItemId);

    Optional<Recipe> findByMenuItemIdAndVariantIdAndIsActiveTrue(Long menuItemId, Long variantId);

    List<Recipe> findAllByMenuItemIdAndIsActiveTrue(Long menuItemId);

    @Query("""
            SELECT DISTINCT r FROM Recipe r
            LEFT JOIN FETCH r.ingredients i
            LEFT JOIN FETCH i.supply
            WHERE r.menuItem.restaurant.id = :rid AND r.isActive = true""")
    List<Recipe> findActiveByRestaurant(@Param("rid") Long restaurantId);
}
