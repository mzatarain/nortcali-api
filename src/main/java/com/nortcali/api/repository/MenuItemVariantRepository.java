package com.nortcali.api.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.nortcali.api.entity.MenuItemVariant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MenuItemVariantRepository extends JpaRepository<MenuItemVariant, Long> {

    List<MenuItemVariant> findByMenuItemIdAndIsActiveTrue(Long menuItemId);

    @Query("""
            SELECT v FROM MenuItemVariant v
            JOIN FETCH v.menuItem m
            LEFT JOIN FETCH m.category c
            WHERE m.restaurant.id = :rid AND m.isActive = true AND v.isActive = true
            ORDER BY c.displayOrder, m.id, v.id""")
    List<MenuItemVariant> findActiveByRestaurant(@Param("rid") Long restaurantId);
}
