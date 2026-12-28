package com.lms.exam.controller.academic;

import com.lms.exam.application.ApiException;
import com.lms.exam.config.DomainConfigurationProperties;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/config/enums")
@PreAuthorize("isAuthenticated()")
public class EnumMetadataController {
    private final DomainConfigurationProperties config;

    public EnumMetadataController(DomainConfigurationProperties config) {
        this.config = config;
    }

    @GetMapping
    @Operation(summary = "Return all property-driven domain value lists from configuration.properties")
    public Map<String, List<String>> all() {
        return config.getValues();
    }

    @GetMapping("/{key}")
    @Operation(summary = "Return values for a single configuration key from configuration.properties")
    public List<String> byKey(@PathVariable String key) {
        List<String> values = config.getValues().getOrDefault(key, List.of());
        if (values.isEmpty()) {
            throw ApiException.notFound("Configuration key not found: " + key);
        }
        return values;
    }
}
