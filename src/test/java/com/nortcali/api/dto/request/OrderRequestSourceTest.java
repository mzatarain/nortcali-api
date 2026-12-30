package com.nortcali.api.dto.request;

import com.nortcali.api.entity.enums.OrderSource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class OrderRequestSourceTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    /** El patrón del request y el enum deben coincidir (bug 2026-12-29: didi_food daba 400). */
    @ParameterizedTest
    @EnumSource(OrderSource.class)
    void aceptaTodasLasFuentesDelEnum(OrderSource source) {
        assertThat(sourceErrors(source.name().toLowerCase())).isZero();
    }

    @Test
    void rechazaOrdenSinFuente() {
        assertThat(sourceErrors(null)).isPositive();
    }

    private static int sourceErrors(String source) {
        OrderRequest request = new OrderRequest();
        request.setSource(source);
        return VALIDATOR.validateProperty(request, "source").size();
    }
}
