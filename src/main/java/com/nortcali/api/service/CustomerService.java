package com.nortcali.api.service;

import com.nortcali.api.dto.request.CustomerRequest;
import com.nortcali.api.dto.response.CustomerResponse;

import java.util.List;

public interface CustomerService {

    List<CustomerResponse> getByRestaurant(Long restaurantId);

    CustomerResponse getById(Long restaurantId, Long id);

    CustomerResponse create(Long restaurantId, CustomerRequest request);

    CustomerResponse update(Long restaurantId, Long id, CustomerRequest request);

    void deactivate(Long restaurantId, Long id);
}
