package com.nortcali.api.service.impl;

import com.nortcali.api.dto.response.MenuMarginResponse;
import com.nortcali.api.entity.Combo;
import com.nortcali.api.entity.ComboItem;
import com.nortcali.api.entity.MenuItem;
import com.nortcali.api.entity.MenuItemVariant;
import com.nortcali.api.entity.Promotion;
import com.nortcali.api.entity.PromotionItem;
import com.nortcali.api.entity.Recipe;
import com.nortcali.api.entity.enums.PromotionType;
import com.nortcali.api.exception.ResourceNotFoundException;
import com.nortcali.api.repository.ComboRepository;
import com.nortcali.api.repository.MenuItemVariantRepository;
import com.nortcali.api.repository.PromotionRepository;
import com.nortcali.api.repository.RecipeRepository;
import com.nortcali.api.repository.RestaurantRepository;
import com.nortcali.api.service.MenuMarginService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Mismo modelo aditivo que el descuento de inventario (receta base + adiciones de la variante),
 * pero con el costo vigente del insumo y no con {@code calculatedCost}, que se congela al guardar
 * la receta.
 */
@Service
@Transactional(readOnly = true)
public class MenuMarginServiceImpl implements MenuMarginService {

    private final RestaurantRepository restaurantRepo;
    private final MenuItemVariantRepository variantRepo;
    private final RecipeRepository recipeRepo;
    private final ComboRepository comboRepo;
    private final PromotionRepository promotionRepo;

    public MenuMarginServiceImpl(RestaurantRepository restaurantRepo,
                                 MenuItemVariantRepository variantRepo,
                                 RecipeRepository recipeRepo,
                                 ComboRepository comboRepo,
                                 PromotionRepository promotionRepo) {
        this.restaurantRepo = restaurantRepo;
        this.variantRepo = variantRepo;
        this.recipeRepo = recipeRepo;
        this.comboRepo = comboRepo;
        this.promotionRepo = promotionRepo;
    }

    @Override
    public List<MenuMarginResponse> getMargins(Long restaurantId) {
        var restaurant = restaurantRepo.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
        LocalDate today = LocalDate.now(ZoneId.of(restaurant.getTimezone()));

        List<MenuItemVariant> variants = variantRepo.findActiveByRestaurant(restaurantId);
        RecipeCosts costs = new RecipeCosts(recipeRepo.findActiveByRestaurant(restaurantId), variants);

        List<MenuMarginResponse> result = new ArrayList<>();
        for (MenuItemVariant variant : variants) {
            MenuItem item = variant.getMenuItem();
            CostSum cost = new CostSum();
            cost.add(costs.of(item, variant), 1, item.getName());
            result.add(cost.toResponse("item", variant.getId(), item.getName(), variant.getName(),
                    item.getCategory() == null ? null : item.getCategory().getName(), variant.getSalePrice()));
        }
        for (Combo combo : comboRepo.findByRestaurantId(restaurantId)) {
            if (!combo.isActive()) continue;
            CostSum cost = new CostSum();
            for (ComboItem ci : combo.getItems()) {
                cost.add(costs.of(ci.getMenuItem(), ci.getVariant()), ci.getQuantity(), ci.getMenuItem().getName());
            }
            result.add(cost.toResponse("combo", combo.getId(), combo.getName(), null, null, combo.getSalePrice()));
        }
        for (Promotion promo : promotionRepo.findByRestaurantId(restaurantId)) {
            if (!promo.isActive() || promo.getEndDate().isBefore(today)) continue;
            // Un 2x1 con un solo platillo son dos piezas de ese platillo
            int quantity = promo.getType() == PromotionType.DOS_X_UNO && promo.getItems().size() == 1 ? 2 : 1;
            CostSum cost = new CostSum();
            for (PromotionItem pi : promo.getItems()) {
                cost.add(costs.of(pi.getMenuItem(), pi.getVariant()), quantity, pi.getMenuItem().getName());
            }
            BigDecimal price = promotionPrice(promo, quantity);
            result.add(cost.toResponse("promotion", promo.getId(), promo.getName(), null, null, price));
        }
        return result;
    }

    /** Mismas reglas que groupPricing.ts en el panel. null si el precio depende de la variante elegida. */
    private static BigDecimal promotionPrice(Promotion promo, int quantity) {
        if (promo.getType() == PromotionType.PRECIO_FIJO) return promo.getDiscountValue();
        if (promo.getItems().isEmpty() || promo.getItems().stream().anyMatch(i -> i.getVariant() == null)) return null;

        List<BigDecimal> prices = promo.getItems().stream()
                .flatMap(i -> Collections.nCopies(quantity, i.getVariant().getSalePrice()).stream())
                .sorted(Comparator.reverseOrder())
                .toList();
        if (promo.getType() == PromotionType.DOS_X_UNO) {
            // De cada par se cobra la más cara
            BigDecimal total = BigDecimal.ZERO;
            for (int i = 0; i < prices.size(); i += 2) total = total.add(prices.get(i));
            return total;
        }
        BigDecimal list = prices.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return list.multiply(new BigDecimal(100).subtract(promo.getDiscountValue()))
                .divide(new BigDecimal(100), 2, RoundingMode.HALF_UP)
                .max(BigDecimal.ZERO);
    }

    private record CostRange(BigDecimal min, BigDecimal max, boolean baseOnly) {}

    /** Costo por unidad de cada platillo según sus recetas activas. */
    private static final class RecipeCosts {

        private final Map<Long, BigDecimal> baseByItem = new HashMap<>();
        private final Map<Long, BigDecimal> extraByVariant = new HashMap<>();
        private final Set<Long> itemsWithVariantRecipes = new LinkedHashSet<>();
        private final Map<Long, List<MenuItemVariant>> activeVariantsByItem = new HashMap<>();

        RecipeCosts(List<Recipe> recipes, List<MenuItemVariant> activeVariants) {
            for (Recipe recipe : recipes) {
                BigDecimal cost = recipe.getIngredients().stream()
                        .map(i -> i.getQuantity().multiply(i.getSupply().getUnitCost()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                if (recipe.getVariant() == null) {
                    baseByItem.put(recipe.getMenuItem().getId(), cost);
                } else {
                    extraByVariant.put(recipe.getVariant().getId(), cost);
                    itemsWithVariantRecipes.add(recipe.getMenuItem().getId());
                }
            }
            for (MenuItemVariant variant : activeVariants) {
                activeVariantsByItem.computeIfAbsent(variant.getMenuItem().getId(), id -> new ArrayList<>()).add(variant);
            }
        }

        /** null si no hay receta. Sin variante definida, abarca de la más barata a la más cara. */
        CostRange of(MenuItem item, MenuItemVariant variant) {
            BigDecimal base = baseByItem.get(item.getId());
            if (variant != null) {
                return ofVariant(item.getId(), base, variant);
            }
            List<CostRange> options = activeVariantsByItem.getOrDefault(item.getId(), List.of()).stream()
                    .map(v -> ofVariant(item.getId(), base, v))
                    .filter(Objects::nonNull)
                    .toList();
            if (options.isEmpty()) {
                return base == null ? null : new CostRange(base, base, false);
            }
            return new CostRange(
                    options.stream().map(CostRange::min).min(BigDecimal::compareTo).orElseThrow(),
                    options.stream().map(CostRange::max).max(BigDecimal::compareTo).orElseThrow(),
                    options.stream().anyMatch(CostRange::baseOnly));
        }

        private CostRange ofVariant(Long itemId, BigDecimal base, MenuItemVariant variant) {
            BigDecimal extra = extraByVariant.get(variant.getId());
            if (base == null && extra == null) return null;
            BigDecimal cost = (base == null ? BigDecimal.ZERO : base).add(extra == null ? BigDecimal.ZERO : extra);
            return new CostRange(cost, cost, extra == null && itemsWithVariantRecipes.contains(itemId));
        }
    }

    /** Suma los componentes de lo que se vende y recuerda cuáles no tienen receta. */
    private static final class CostSum {

        private BigDecimal min = BigDecimal.ZERO;
        private BigDecimal max = BigDecimal.ZERO;
        private boolean baseOnly;
        private boolean empty = true;
        private final Set<String> missing = new LinkedHashSet<>();

        void add(CostRange cost, int quantity, String itemName) {
            empty = false;
            if (cost == null) {
                missing.add(itemName);
                return;
            }
            BigDecimal qty = BigDecimal.valueOf(quantity);
            min = min.add(cost.min().multiply(qty));
            max = max.add(cost.max().multiply(qty));
            baseOnly |= cost.baseOnly();
        }

        MenuMarginResponse toResponse(String kind, Long id, String name, String variantName,
                                      String categoryName, BigDecimal salePrice) {
            if (empty || !missing.isEmpty()) {
                return new MenuMarginResponse(kind, id, name, variantName, categoryName, salePrice,
                        null, null, null, null, "missing", List.copyOf(missing));
            }
            BigDecimal costMin = min.setScale(2, RoundingMode.HALF_UP);
            BigDecimal costMax = max.setScale(2, RoundingMode.HALF_UP);
            return new MenuMarginResponse(kind, id, name, variantName, categoryName, salePrice,
                    costMin, costMax,
                    salePrice == null ? null : salePrice.subtract(costMax),
                    salePrice == null ? null : salePrice.subtract(costMin),
                    baseOnly ? "base_only" : "complete", List.of());
        }
    }
}
