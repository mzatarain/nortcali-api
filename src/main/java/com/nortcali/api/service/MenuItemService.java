package com.nortcali.api.service;

import com.nortcali.api.dto.request.MenuItemRequest;
import com.nortcali.api.dto.response.MenuItemResponse;

import java.util.List;

public interface MenuItemService {

    List<MenuItemResponse> getByRestaurant(Long restaurantId);

    MenuItemResponse getById(Long restaurantId, Long id);

    MenuItemResponse create(Long restaurantId, MenuItemRequest request);

    MenuItemResponse update(Long restaurantId, Long id, MenuItemRequest request);

    void deactivate(Long restaurantId, Long id);
}
