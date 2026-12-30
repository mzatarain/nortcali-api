package com.nortcali.api.entity.converter;

import com.nortcali.api.entity.enums.CustomerDataStatus;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class CustomerDataStatusConverter implements AttributeConverter<CustomerDataStatus, String> {
    @Override
    public String convertToDatabaseColumn(CustomerDataStatus attribute) {
        return attribute == null ? null : attribute.name().toLowerCase();
    }
    @Override
    public CustomerDataStatus convertToEntityAttribute(String dbData) {
        return dbData == null ? null : CustomerDataStatus.valueOf(dbData.toUpperCase());
    }
}
