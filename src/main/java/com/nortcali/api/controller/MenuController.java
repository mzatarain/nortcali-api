package com.nortcali.api.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import com.nortcali.api.service.MenuMarginService;
import com.nortcali.api.dto.response.MenuMarginResponse;
import com.nortcali.api.dto.request.MenuCategoryRequest;
import com.nortcali.api.dto.request.MenuItemRequest;
import com.nortcali.api.dto.request.MenuItemVariantRequest;
import com.nortcali.api.dto.response.MenuCategoryResponse;
import com.nortcali.api.dto.response.MenuItemResponse;
import com.nortcali.api.dto.response.MenuItemVariantResponse;
import com.nortcali.api.dto.request.RecipeRequest;
import com.nortcali.api.dto.response.RecipeResponse;
import com.nortcali.api.service.MenuCategoryService;
import com.nortcali.api.service.MenuItemService;
import com.nortcali.api.service.MenuItemVariantService;
import com.nortcali.api.service.RecipeService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@Slf4j
public class MenuController {

    private final MenuCategoryService categoryService;
    private final MenuItemService itemService;
    private final MenuItemVariantService variantService;
    private final RecipeService recipeService;
    private final MenuMarginService marginService;

    public MenuController(MenuCategoryService categoryService,
                          MenuItemService itemService,
                          MenuItemVariantService variantService,
                          RecipeService recipeService,
                          MenuMarginService marginService) {
        this.categoryService = categoryService;
        this.itemService = itemService;
        this.variantService = variantService;
        this.recipeService = recipeService;
        this.marginService = marginService;
    }

    /* =====================
     * CATEGORIES
     * ===================== */

    @GetMapping("/restaurants/{restaurantId}/menu/categories")
    public ResponseEntity<List<MenuCategoryResponse>> getCategories(@PathVariable Long restaurantId) {
        return ResponseEntity.ok(categoryService.getByRestaurant(restaurantId));
    }

    @GetMapping("/restaurants/{restaurantId}/menu/categories/{id}")
    public ResponseEntity<MenuCategoryResponse> getCategoryById(@PathVariable Long restaurantId,
                                                                @PathVariable Long id) {
        return ResponseEntity.ok(categoryService.getById(restaurantId, id));
    }

    @PostMapping("/restaurants/{restaurantId}/menu/categories")
    public ResponseEntity<MenuCategoryResponse> createCategory(@PathVariable Long restaurantId,
                                                               @Valid @RequestBody MenuCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(categoryService.create(restaurantId, request));
    }

    @PutMapping("/restaurants/{restaurantId}/menu/categories/{id}")
    public ResponseEntity<MenuCategoryResponse> updateCategory(@PathVariable Long restaurantId,
                                                               @PathVariable Long id,
                                                               @Valid @RequestBody MenuCategoryRequest request) {
        return ResponseEntity.ok(categoryService.update(restaurantId, id, request));
    }

    @DeleteMapping("/restaurants/{restaurantId}/menu/categories/{id}")
    public ResponseEntity<Void> deactivateCategory(@PathVariable Long restaurantId,
                                                   @PathVariable Long id) {
        categoryService.deactivate(restaurantId, id);
        return ResponseEntity.noContent().build();
    }

    /* =====================
     * ITEMS
     * ===================== */

    @GetMapping("/restaurants/{restaurantId}/menu/items")
    public ResponseEntity<List<MenuItemResponse>> getItems(@PathVariable Long restaurantId) {
        return ResponseEntity.ok(itemService.getByRestaurant(restaurantId));
    }

    @GetMapping("/restaurants/{restaurantId}/menu/items/{id}")
    public ResponseEntity<MenuItemResponse> getItemById(@PathVariable Long restaurantId,
                                                        @PathVariable Long id) {
        return ResponseEntity.ok(itemService.getById(restaurantId, id));
    }

    @PostMapping("/restaurants/{restaurantId}/menu/items")
    public ResponseEntity<MenuItemResponse> createItem(@PathVariable Long restaurantId,
                                                       @Valid @RequestBody MenuItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(itemService.create(restaurantId, request));
    }

    @PutMapping("/restaurants/{restaurantId}/menu/items/{id}")
    public ResponseEntity<MenuItemResponse> updateItem(@PathVariable Long restaurantId,
                                                       @PathVariable Long id,
                                                       @Valid @RequestBody MenuItemRequest request) {
        return ResponseEntity.ok(itemService.update(restaurantId, id, request));
    }

    @DeleteMapping("/restaurants/{restaurantId}/menu/items/{id}")
    public ResponseEntity<Void> deactivateItem(@PathVariable Long restaurantId,
                                               @PathVariable Long id) {
        itemService.deactivate(restaurantId, id);
        return ResponseEntity.noContent().build();
    }

    /* =====================
     * VARIANTS
     * ===================== */

    @GetMapping("/restaurants/{restaurantId}/menu-items/{itemId}/variants")
    public ResponseEntity<List<MenuItemVariantResponse>> getVariants(@PathVariable Long restaurantId,
                                                                      @PathVariable Long itemId) {
        return ResponseEntity.ok(variantService.getByMenuItem(restaurantId, itemId));
    }

    @GetMapping("/restaurants/{restaurantId}/menu-items/{itemId}/variants/{variantId}")
    public ResponseEntity<MenuItemVariantResponse> getVariantById(@PathVariable Long restaurantId,
                                                                   @PathVariable Long itemId,
                                                                   @PathVariable Long variantId) {
        return ResponseEntity.ok(variantService.getById(restaurantId, variantId));
    }

    @PostMapping("/restaurants/{restaurantId}/menu-items/{itemId}/variants")
    public ResponseEntity<MenuItemVariantResponse> createVariant(@PathVariable Long restaurantId,
                                                                  @PathVariable Long itemId,
                                                                  @Valid @RequestBody MenuItemVariantRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(variantService.create(restaurantId, itemId, request));
    }

    @PutMapping("/restaurants/{restaurantId}/menu-items/{itemId}/variants/{variantId}")
    public ResponseEntity<MenuItemVariantResponse> updateVariant(@PathVariable Long restaurantId,
                                                                  @PathVariable Long itemId,
                                                                  @PathVariable Long variantId,
                                                                  @Valid @RequestBody MenuItemVariantRequest request) {
        return ResponseEntity.ok(variantService.update(restaurantId, variantId, request));
    }

    @DeleteMapping("/restaurants/{restaurantId}/menu-items/{itemId}/variants/{variantId}")
    public ResponseEntity<Void> deactivateVariant(@PathVariable Long restaurantId,
                                                   @PathVariable Long itemId,
                                                   @PathVariable Long variantId) {
        variantService.deactivate(restaurantId, variantId);
        return ResponseEntity.noContent().build();
    }

    /* =====================
     * RECIPE
     * ===================== */

    @GetMapping("/restaurants/{restaurantId}/menu-items/{itemId}/recipe")
    public ResponseEntity<RecipeResponse> getRecipe(@PathVariable Long restaurantId,
                                                     @PathVariable Long itemId) {
        return ResponseEntity.ok(recipeService.getByMenuItem(restaurantId, itemId));
    }

    @GetMapping("/restaurants/{restaurantId}/menu-items/{itemId}/recipes")
    public ResponseEntity<List<RecipeResponse>> getAllRecipes(@PathVariable Long restaurantId,
                                                               @PathVariable Long itemId) {
        return ResponseEntity.ok(recipeService.getAllByMenuItem(restaurantId, itemId));
    }

    @PostMapping("/restaurants/{restaurantId}/menu-items/{itemId}/recipe")
    public ResponseEntity<RecipeResponse> createOrUpdateRecipe(@PathVariable Long restaurantId,
                                                               @PathVariable Long itemId,
                                                               @Valid @RequestBody RecipeRequest request) {
        return ResponseEntity.ok(recipeService.createOrUpdate(restaurantId, itemId, request));
    }

    /* =====================
     * COSTS AND MARGINS
     * ===================== */

    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','TENANT_ADMIN')")
    @GetMapping("/restaurants/{restaurantId}/menu/margins")
    public ResponseEntity<List<MenuMarginResponse>> getMargins(@PathVariable Long restaurantId) {
        return ResponseEntity.ok(marginService.getMargins(restaurantId));
    }
}
