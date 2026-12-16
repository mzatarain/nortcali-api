package com.nortcali.api.service.impl;

import com.nortcali.api.service.TenantScopedLookup;
import com.nortcali.api.dto.request.MenuItemRequest;
import com.nortcali.api.dto.response.MenuItemResponse;
import com.nortcali.api.entity.MenuItem;
import com.nortcali.api.exception.BusinessRuleException;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.mapper.MenuItemMapper;
import com.nortcali.api.repository.MenuCategoryRepository;
import com.nortcali.api.repository.MenuItemRepository;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.service.MenuItemService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
@Slf4j
public class MenuItemServiceImpl implements MenuItemService {

    private final TenantScopedLookup lookup;

    private final MenuItemRepository itemRepo;
    private final RestaurantRepository restaurantRepo;
    private final MenuCategoryRepository categoryRepo;
    private final MenuItemMapper mapper;

    public MenuItemServiceImpl(MenuItemRepository itemRepo,
                               RestaurantRepository restaurantRepo,
                               MenuCategoryRepository categoryRepo,
                               MenuItemMapper mapper,
                               TenantScopedLookup lookup) {
        this.lookup = lookup;
        this.itemRepo = itemRepo;
        this.restaurantRepo = restaurantRepo;
        this.categoryRepo = categoryRepo;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuItemResponse> getByRestaurant(Long restaurantId) {
        return itemRepo.findByRestaurantIdAndIsActiveTrue(restaurantId)
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public MenuItemResponse getById(Long restaurantId, Long id) {
        return mapper.toResponse(findOwned(restaurantId, id));
    }

    @Override
    public MenuItemResponse create(Long restaurantId, MenuItemRequest request) {
        restaurantRepo.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));

        var category = categoryRepo.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("MenuCategory", request.getCategoryId()));

        // Verificar que la categoría pertenece al mismo restaurante
        if (!category.getRestaurant().getId().equals(restaurantId)) {
            throw new BusinessRuleException("La categoría no pertenece al restaurante indicado");
        }

        MenuItem entity = mapper.toEntity(request);
        entity.setRestaurant(restaurantRepo.getReferenceById(restaurantId));
        entity.setCategory(category);
        log.info("Creando platillo '{}' para restaurante {}", request.getName(), restaurantId);
        return mapper.toResponse(itemRepo.save(entity));
    }

    @Override
    public MenuItemResponse update(Long restaurantId, Long id, MenuItemRequest request) {
        MenuItem entity = findOwned(restaurantId, id);

        var category = lookup.menuCategory(restaurantId, request.getCategoryId());

        mapper.updateEntity(request, entity);
        entity.setCategory(category);
        return mapper.toResponse(itemRepo.save(entity));
    }

    @Override
    public void deactivate(Long restaurantId, Long id) {
        MenuItem entity = findOwned(restaurantId, id);
        entity.setActive(false);
        itemRepo.save(entity);
        log.info("Platillo {} desactivado", id);
    }

    private MenuItem findOrThrow(Long id) {
        return itemRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("MenuItem", id));
    }

    /** Busca el registro solo dentro del restaurante de la ruta — 404 si es de otro restaurante (no revela que existe). */
    private MenuItem findOwned(Long restaurantId, Long id) {
        MenuItem entity = findOrThrow(id);
        if (!entity.getRestaurant().getId().equals(restaurantId)) {
            throw new ResourceNotFoundException("MenuItem", id);
        }
        return entity;
    }
}
