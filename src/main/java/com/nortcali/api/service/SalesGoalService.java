package com.nortcali.api.service;

import com.nortcali.api.dto.request.SalesGoalsRequest;
import com.nortcali.api.dto.response.SalesGoalResponse;

import java.util.List;

public interface SalesGoalService {

    /** Siempre devuelve los 7 días (domingo a sábado); goalAmount null si el día no tiene meta. */
    List<SalesGoalResponse> getByRestaurant(Long restaurantId);

    List<SalesGoalResponse> replace(Long restaurantId, SalesGoalsRequest request);
}
