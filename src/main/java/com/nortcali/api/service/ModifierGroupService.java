package com.nortcali.api.service;

import com.nortcali.api.dto.request.ModifierGroupRequest;
import com.nortcali.api.dto.request.ModifierRequest;
import com.nortcali.api.dto.response.ModifierGroupResponse;
import com.nortcali.api.dto.response.ModifierResponse;

import java.util.List;

public interface ModifierGroupService {

    List<ModifierGroupResponse> getByRestaurant(Long restaurantId);
    ModifierGroupResponse create(Long restaurantId, ModifierGroupRequest request);
    ModifierGroupResponse update(Long restaurantId, Long groupId, ModifierGroupRequest request);
    void delete(Long restaurantId, Long groupId);

    List<ModifierResponse> getModifiers(Long restaurantId, Long groupId);
    ModifierResponse addModifier(Long restaurantId, Long groupId, ModifierRequest request);
    ModifierResponse updateModifier(Long restaurantId, Long groupId, Long modifierId, ModifierRequest request);
    void deleteModifier(Long restaurantId, Long groupId, Long modifierId);
}
