package com.nortcali.api.service.impl;

import com.nortcali.api.dto.response.MenuMarginResponse;
import com.nortcali.api.entity.*;
import com.nortcali.api.entity.enums.PromotionType;
import com.nortcali.api.repository.RecipeRepository;
import com.nortcali.api.service.MenuMarginService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

/** Los datos se guardan en H2 y se deshacen al final de cada prueba. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MenuMarginServiceIntegrationTest {

    @Autowired MenuMarginService service;
    @Autowired RecipeRepository recipeRepo;
    @Autowired EntityManager em;

    private Restaurant restaurant;
    private Unit unit;
    private MenuCategory category;
    private MenuItem pizza;
    private MenuItemVariant pepperoni;
    private MenuItemVariant suprema;

    @BeforeEach
    void setUp() {
        Country country = new Country();
        country.setName("México");
        em.persist(country);
        State state = new State();
        state.setName("Baja California");
        state.setCountry(country);
        em.persist(state);
        City city = new City();
        city.setName("Tijuana");
        city.setState(state);
        em.persist(city);
        Tenant tenant = new Tenant();
        tenant.setName("Margen");
        em.persist(tenant);
        restaurant = new Restaurant();
        restaurant.setName("Margen");
        restaurant.setTenant(tenant);
        restaurant.setTimezone("America/Tijuana");
        restaurant.setCity(city);
        restaurant.setState(state);
        restaurant.setCountry(country);
        em.persist(restaurant);
        unit = new Unit();
        unit.setName("Pieza");
        unit.setAbbreviation("pz");
        unit.setTenant(tenant);
        em.persist(unit);
        category = new MenuCategory();
        category.setName("Pizzas");
        category.setRestaurant(restaurant);
        em.persist(category);

        pizza = item("Mediana");
        pepperoni = variant(pizza, "Pepperoni", "170");
        suprema = variant(pizza, "Suprema", "240");
        recipe(pizza, null, "40");
        recipe(pizza, pepperoni, "5");
        recipe(pizza, suprema, "25");
    }

    @Test
    void variantCostIsBasePlusItsOwnExtras() {
        assertMargin(find("item", "Mediana", "Pepperoni"), "170", "45", "45", "125", "125", "complete");
    }

    @Test
    void usesTheCurrentSupplyCostInsteadOfTheOneSavedInTheRecipe() {
        recipeRepo.findByMenuItemIdAndVariantIdAndIsActiveTrue(pizza.getId(), pepperoni.getId())
                .orElseThrow().getIngredients().getFirst().getSupply().setUnitCost(new BigDecimal("15"));

        assertMargin(find("item", "Mediana", "Pepperoni"), "170", "55", "55", "115", "115", "complete");
    }

    @Test
    void flagsVariantWithoutItsOwnRecipeWhenItsSiblingsHaveOne() {
        variant(pizza, "Carnes", "220");

        assertMargin(find("item", "Mediana", "Carnes"), "220", "40", "40", "180", "180", "base_only");
    }

    @Test
    void comboWithOpenVariantReturnsARangeAndMultipliesQuantities() {
        combo("Doble", "390", pizza, null, 2);

        assertMargin(find("combo", "Doble", null), "390", "90", "130", "260", "300", "complete");
    }

    @Test
    void comboWithAnItemWithoutRecipeHasNoMargin() {
        MenuItem wings = item("Alitas");
        variant(wings, "BBQ", "150");
        combo("Alitas solas", "150", wings, null, 1);

        MenuMarginResponse margin = find("combo", "Alitas solas", null);
        assertThat(margin.costStatus()).isEqualTo("missing");
        assertThat(margin.missingRecipes()).containsExactly("Alitas");
        assertThat(margin.costMin()).isNull();
        assertThat(margin.marginMin()).isNull();
    }

    @Test
    void fixedPricePromotionUsesItsPriceAndExpiredOnesAreLeftOut() {
        promotion("Pepperoni y especialidad", PromotionType.PRECIO_FIJO, "340", LocalDate.now().plusYears(1));
        promotion("Mitad de precio", PromotionType.PORCENTAJE, "50", LocalDate.now().plusYears(1));
        promotion("Vencida", PromotionType.PRECIO_FIJO, "400", LocalDate.now().minusDays(3));

        assertMargin(find("promotion", "Pepperoni y especialidad", null), "340", "90", "110", "230", "250", "complete");
        MenuMarginResponse percent = find("promotion", "Mitad de precio", null);
        assertThat(percent.salePrice()).isNull();
        assertThat(percent.costMin()).isEqualByComparingTo("90");
        assertThat(percent.marginMin()).isNull();
        assertThat(margins()).noneMatch(m -> m.name().equals("Vencida"));
    }

    @Test
    void twoForOneChargesTheMostExpensiveAndPercentageDiscountsTheMenuPrice() {
        LocalDate nextYear = LocalDate.now().plusYears(1);
        promotion("2x1 distintas", PromotionType.DOS_X_UNO, "0", nextYear, pepperoni, suprema);
        promotion("2x1 pepperoni", PromotionType.DOS_X_UNO, "0", nextYear, pepperoni);
        promotion("20 menos", PromotionType.PORCENTAJE, "20", nextYear, pepperoni);

        assertMargin(find("promotion", "2x1 distintas", null), "240", "110", "110", "130", "130", "complete");
        assertMargin(find("promotion", "2x1 pepperoni", null), "170", "90", "90", "80", "80", "complete");
        assertMargin(find("promotion", "20 menos", null), "136", "45", "45", "91", "91", "complete");
    }

    @Test
    void baseRecipeIsFoundEvenWhenVariantsHaveTheirOwn() {
        // Antes se buscaba sin filtrar variante: varias coincidencias y no se podía editar la base
        assertThat(recipeRepo.findByMenuItemIdAndVariantIdIsNullAndIsActiveTrue(pizza.getId()))
                .get().satisfies(r -> assertThat(r.getVariant()).isNull());
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private List<MenuMarginResponse> margins() {
        em.flush();
        em.clear();
        return service.getMargins(restaurant.getId());
    }

    private MenuMarginResponse find(String kind, String name, String variantName) {
        return margins().stream()
                .filter(m -> m.kind().equals(kind) && m.name().equals(name)
                        && Objects.equals(m.variantName(), variantName))
                .findFirst().orElseThrow();
    }

    private static void assertMargin(MenuMarginResponse m, String price, String costMin, String costMax,
                                     String marginMin, String marginMax, String status) {
        assertThat(m.salePrice()).isEqualByComparingTo(price);
        assertThat(m.costMin()).isEqualByComparingTo(costMin);
        assertThat(m.costMax()).isEqualByComparingTo(costMax);
        assertThat(m.marginMin()).isEqualByComparingTo(marginMin);
        assertThat(m.marginMax()).isEqualByComparingTo(marginMax);
        assertThat(m.costStatus()).isEqualTo(status);
    }

    private MenuItem item(String name) {
        MenuItem item = new MenuItem();
        item.setName(name);
        item.setRestaurant(restaurant);
        item.setCategory(category);
        em.persist(item);
        return item;
    }

    private MenuItemVariant variant(MenuItem item, String name, String price) {
        MenuItemVariant variant = new MenuItemVariant();
        variant.setMenuItem(item);
        variant.setName(name);
        variant.setSalePrice(new BigDecimal(price));
        em.persist(variant);
        return variant;
    }

    private void recipe(MenuItem item, MenuItemVariant variant, String cost) {
        Supply supply = new Supply();
        supply.setName("Insumo " + cost);
        supply.setUnitCost(new BigDecimal(cost));
        supply.setRestaurant(restaurant);
        supply.setUnit(unit);
        em.persist(supply);
        Recipe recipe = new Recipe();
        recipe.setMenuItem(item);
        recipe.setVariant(variant);
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setRecipe(recipe);
        ingredient.setSupply(supply);
        ingredient.setUnit(unit);
        ingredient.setQuantity(BigDecimal.ONE);
        ingredient.setCalculatedCost(new BigDecimal(cost));
        recipe.getIngredients().add(ingredient);
        em.persist(recipe);
    }

    private void combo(String name, String price, MenuItem item, MenuItemVariant variant, int quantity) {
        Combo combo = new Combo();
        combo.setName(name);
        combo.setSalePrice(new BigDecimal(price));
        combo.setRestaurant(restaurant);
        ComboItem ci = new ComboItem();
        ci.setCombo(combo);
        ci.setMenuItem(item);
        ci.setVariant(variant);
        ci.setQuantity(quantity);
        combo.getItems().add(ci);
        em.persist(combo);
    }

    /** Sin variantes: una pepperoni + una a elección, como la promoción real de $340. */
    private void promotion(String name, PromotionType type, String value, LocalDate endDate, MenuItemVariant... variants) {
        Promotion promo = new Promotion();
        promo.setName(name);
        promo.setType(type);
        promo.setDiscountValue(new BigDecimal(value));
        promo.setStartDate(LocalDate.now().minusYears(1));
        promo.setEndDate(endDate);
        promo.setRestaurant(restaurant);
        for (MenuItemVariant v : variants.length > 0 ? variants : new MenuItemVariant[]{pepperoni, null}) {
            PromotionItem pi = new PromotionItem();
            pi.setPromotion(promo);
            pi.setMenuItem(pizza);
            pi.setVariant(v);
            promo.getItems().add(pi);
        }
        em.persist(promo);
    }
}
