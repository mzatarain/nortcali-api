package com.nortcali.api.service;

import com.nortcali.api.dto.request.SupplyPurchaseRequest;
import com.nortcali.api.dto.response.SupplyPurchaseResponse;

public interface SupplyPurchaseService {

    SupplyPurchaseResponse register(Long restaurantId, SupplyPurchaseRequest request);
}
