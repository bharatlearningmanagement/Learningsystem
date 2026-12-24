package com.lms.exam.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Centralised property-driven enum registry loaded from {@code application-emums.yml}.
 * Exposes all configurable business dropdowns & domain values without breaking
 * type-safe JPA {@code @Enumerated} mappings or existing state machines.
 */
@Component
@ConfigurationProperties(prefix = "emums")
public class EnumRegistryProperties {
    private Map<String, List<String>> enums = new LinkedHashMap<>();

    public Map<String, List<String>> getEnums() {
        return enums;
    }

    public void setEnums(Map<String, List<String>> enums) {
        this.enums = enums == null ? new LinkedHashMap<>() : new LinkedHashMap<>(enums);
    }

    public List<String> valuesOf(String key) {
        return enums.getOrDefault(key, List.of());
    }
}
