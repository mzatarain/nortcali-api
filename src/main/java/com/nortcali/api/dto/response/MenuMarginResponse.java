package com.nortcali.api.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * Costo y margen de algo que se vende: una variante de platillo, un combo o una promoción.
 * El costo es un rango porque un combo puede dejar la variante a elección ("cualquier mediana").
 *
 * @param kind           item | combo | promotion
 * @param id             id de la variante, del combo o de la promoción según {@code kind}
 * @param salePrice      null si el precio de la promoción depende de la variante elegida
 * @param costMin        null si falta la receta de algún componente (el costo sería engañoso)
 * @param costStatus     complete | base_only (alguna variante solo tiene la receta base) | missing
 * @param missingRecipes platillos sin receta cuando {@code costStatus} es missing
 */
public record MenuMarginResponse(
        String kind,
        Long id,
        String name,
        String variantName,
        String categoryName,
        BigDecimal salePrice,
        BigDecimal costMin,
        BigDecimal costMax,
        BigDecimal marginMin,
        BigDecimal marginMax,
        String costStatus,
        List<String> missingRecipes) {}
