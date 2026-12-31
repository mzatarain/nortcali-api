package com.nortcali.api.mapper;

import com.nortcali.api.dto.request.SupplyRequest;
import com.nortcali.api.entity.Supply;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class SupplyMapperTest {

    private final SupplyMapper mapper = Mappers.getMapper(SupplyMapper.class);

    @Test
    void savesTheGroupTrimmedAndIndependentOfTheSupplier() {
        SupplyRequest request = new SupplyRequest();
        request.setSupplier("RV Food");
        request.setSupplyGroup("  Proveedores de pizza ");
        request.setCurrentStock(BigDecimal.ONE);
        request.setMinimumStock(BigDecimal.ZERO);

        Supply supply = mapper.toEntity(request);

        assertThat(supply.getSupplier()).isEqualTo("RV Food");
        assertThat(supply.getSupplyGroup()).isEqualTo("Proveedores de pizza");
        assertThat(mapper.toResponse(supply).supplyGroup()).isEqualTo("Proveedores de pizza");
    }

    @Test
    void blankGroupClearsIt() {
        Supply supply = new Supply();
        supply.setSupplyGroup("Mercado");
        SupplyRequest request = new SupplyRequest();
        request.setSupplyGroup("  ");
        request.setCurrentStock(supply.getCurrentStock());
        request.setMinimumStock(supply.getMinimumStock());

        mapper.updateEntity(request, supply);

        assertThat(supply.getSupplyGroup()).isNull();
    }
}
