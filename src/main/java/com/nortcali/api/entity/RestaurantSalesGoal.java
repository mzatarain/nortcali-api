package com.nortcali.api.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;

/** Meta de venta de un día de la semana (0 = domingo … 6 = sábado). goalAmount = 0 → cerrado. */
@Entity
@Table(name = "restaurant_sales_goals")
public class RestaurantSalesGoal {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "restaurant_id", nullable = false)
    private Restaurant restaurant;

    @Column(name = "day_of_week", nullable = false)
    private Integer dayOfWeek;

    @Column(name = "goal_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal goalAmount;

    public RestaurantSalesGoal() {}

    public RestaurantSalesGoal(Restaurant restaurant, Integer dayOfWeek, BigDecimal goalAmount) {
        this.restaurant = restaurant;
        this.dayOfWeek = dayOfWeek;
        this.goalAmount = goalAmount;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Restaurant getRestaurant() { return restaurant; }
    public void setRestaurant(Restaurant restaurant) { this.restaurant = restaurant; }

    public Integer getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(Integer dayOfWeek) { this.dayOfWeek = dayOfWeek; }

    public BigDecimal getGoalAmount() { return goalAmount; }
    public void setGoalAmount(BigDecimal goalAmount) { this.goalAmount = goalAmount; }
}
