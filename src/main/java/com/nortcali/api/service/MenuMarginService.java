package com.nortcali.api.service;

import com.nortcali.api.dto.response.MenuMarginResponse;

import java.util.List;

public interface MenuMarginService {

    /** Costo y margen de cada variante, combo y promoción vigentes del restaurante. */
    List<MenuMarginResponse> getMargins(Long restaurantId);
}
