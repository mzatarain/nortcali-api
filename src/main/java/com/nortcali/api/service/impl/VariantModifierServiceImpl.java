package com.nortcali.api.service.impl;

import com.nortcali.api.service.TenantScopedLookup;
import com.nortcali.api.dto.request.VariantModifierRequest;
import com.nortcali.api.dto.response.VariantModifierResponse;
import com.nortcali.api.entity.MenuItemVariant;
import com.nortcali.api.entity.VariantModifier;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.mapper.ModifierGroupMapper;
import com.nortcali.api.repository.MenuItemVariantRepository;
import com.nortcali.api.repository.ModifierRepository;
import com.nortcali.api.repository.VariantModifierRepository;
import com.nortcali.api.service.VariantModifierService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
@Slf4j
public class VariantModifierServiceImpl implements VariantModifierService {

    private final TenantScopedLookup lookup;

    private final VariantModifierRepository vmRepo;
    private final MenuItemVariantRepository variantRepo;
    private final ModifierRepository modifierRepo;
    private final ModifierGroupMapper mapper;

    public VariantModifierServiceImpl(VariantModifierRepository vmRepo,
                                      MenuItemVariantRepository variantRepo,
                                      ModifierRepository modifierRepo,
                                      ModifierGroupMapper mapper,
                                      TenantScopedLookup lookup) {
        this.lookup = lookup;
        this.vmRepo = vmRepo;
        this.variantRepo = variantRepo;
        this.modifierRepo = modifierRepo;
        this.mapper = mapper;
    }

    @Override @Transactional(readOnly = true)
    public List<VariantModifierResponse> getByVariant(Long restaurantId, Long variantId) {
        requireVariantInRestaurant(restaurantId, variantId);
        return vmRepo.findByVariantId(variantId).stream()
                .map(mapper::toVariantModifierResponse).toList();
    }

    @Override
    public VariantModifierResponse add(Long restaurantId, Long variantId, VariantModifierRequest request) {
        var variant = requireVariantInRestaurant(restaurantId, variantId);
        var modifier = lookup.modifier(restaurantId, request.getModifierId());

        if (vmRepo.findByVariantIdAndModifierId(variantId, request.getModifierId()).isPresent()) {
            throw new BusinessRuleException("El modificador ya está asignado a esta variante");
        }

        VariantModifier vm = new VariantModifier();
        vm.setVariant(variant);
        vm.setModifier(modifier);
        vm.setPrice(request.getPrice());
        return mapper.toVariantModifierResponse(vmRepo.save(vm));
    }

    @Override
    public void remove(Long restaurantId, Long variantId, Long modifierId) {
        requireVariantInRestaurant(restaurantId, variantId);
        if (vmRepo.findByVariantIdAndModifierId(variantId, modifierId).isEmpty()) {
            throw new ResourceNotFoundException("VariantModifier", modifierId);
        }
        vmRepo.deleteByVariantIdAndModifierId(variantId, modifierId);
    }

    private MenuItemVariant requireVariantInRestaurant(Long restaurantId, Long variantId) {
        var variant = variantRepo.findById(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("MenuItemVariant", variantId));
        if (!variant.getMenuItem().getRestaurant().getId().equals(restaurantId)) {
            throw new ResourceNotFoundException("MenuItemVariant", variantId);
        }
        return variant;
    }
}
