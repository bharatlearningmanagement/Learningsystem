package com.lms.exam.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnumRegistryPropertiesTest {

    @Test
    void applicationEnumsYamlLoadsAllCoreGroups() throws Exception {
        List<PropertySource<?>> loaded = new YamlPropertySourceLoader()
                .load("application-emums", new ClassPathResource("application-emums.yml"));
        assertFalse(loaded.isEmpty(), "application-emums.yml should load");
        PropertySource<?> ps = loaded.getFirst();

        for (String key : List.of(
                "exam-types", "exam-modes", "exam-statuses", "question-difficulties",
                "question-types", "academic-patterns", "degree-levels", "subject-types",
                "department-types", "department-statuses", "university-types",
                "tenant-statuses", "role-scope-levels", "subscription-plan-codes")) {
            assertNotNull(ps.getProperty("emums.enums." + key + "[0]"),
                    "Missing property group: emums.enums." + key);
        }

        EnumRegistryProperties props = new EnumRegistryProperties();
        props.getEnums().put("exam-types", List.of("OBJECTIVE", "DESCRIPTIVE", "MIXED", "CODING"));
        assertTrue(props.valuesOf("exam-types").contains("DESCRIPTIVE"));
    }
}
