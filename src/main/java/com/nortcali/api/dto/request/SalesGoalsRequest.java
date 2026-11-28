package com.nortcali.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Reemplaza las metas de la semana completa. Un día que no viene en la lista, o que viene con
 * goalAmount = null, queda sin meta. goalAmount = 0 significa "cerrado".
 */
public class SalesGoalsRequest {

    @NotNull
    @Size(max = 7)
    @Valid
    private List<DayGoal> goals = new ArrayList<>();

    public List<DayGoal> getGoals() { return goals; }
    public void setGoals(List<DayGoal> goals) { this.goals = goals; }

    public static class DayGoal {

        @NotNull
        @Min(0) @Max(6)
        private Integer dayOfWeek;

        @DecimalMin("0.00")
        @Digits(integer = 8, fraction = 2)
        private BigDecimal goalAmount;

        public Integer getDayOfWeek() { return dayOfWeek; }
        public void setDayOfWeek(Integer dayOfWeek) { this.dayOfWeek = dayOfWeek; }

        public BigDecimal getGoalAmount() { return goalAmount; }
        public void setGoalAmount(BigDecimal goalAmount) { this.goalAmount = goalAmount; }
    }
}
