package com.lms.exam.controller.academic;

import com.lms.exam.application.ApiException;
import com.lms.exam.config.EnumRegistryProperties;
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
    private final EnumRegistryProperties registry;

    public EnumMetadataController(EnumRegistryProperties registry) {
        this.registry = registry;
    }

    @GetMapping
    @Operation(summary = "Return all property-driven enum lists from application-enums.yml")
    public Map<String, List<String>> all() {
        return registry.getEnums();
    }

    @GetMapping("/{key}")
    @Operation(summary = "Return values for a single enum key from application-enums.yml")
    public List<String> byKey(@PathVariable String key) {
        List<String> values = registry.valuesOf(key);
        if (values.isEmpty()) {
            throw ApiException.notFound("Enum key not found: " + key);
        }
        return values;
    }
}
