package com.hireready.hireready.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.List;

// Stores a short list of phrases in one TEXT column, one phrase per line.
@Converter
public class LinesConverter implements AttributeConverter<List<String>, String> {

    @Override
    public String convertToDatabaseColumn(List<String> lines) {
        return lines == null ? "" : String.join("\n", lines.stream().map(line -> line.replaceAll("\\s+", " ").trim()).toList());
    }

    @Override
    public List<String> convertToEntityAttribute(String column) {
        return column == null ? List.of() : column.lines().filter(line -> !line.isBlank()).toList();
    }
}
