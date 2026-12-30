package com.lms.exam.query.metadata;

import com.lms.exam.query.model.FilterDataType;
import com.lms.exam.query.model.FilterOperator;

import java.util.List;
import java.util.Set;

public record FieldMetadata(
        String field,
        String label,
        FilterDataType type,
        boolean filterable,
        boolean searchable,
        boolean sortable,
        boolean exportable,
        boolean dateRangeSupported,
        List<FilterOperator> operators,
        List<String> enumValues,
        DropdownSource dropdownSource,
        Set<String> allowedRoles,
        Set<String> exportAllowedRoles
) {
    public FieldMetadata {
        if (operators == null || operators.isEmpty()) {
            operators = filterable ? FilterOperator.defaultOperatorsFor(type) : List.of();
        } else {
            operators = List.copyOf(operators);
        }
        enumValues = enumValues == null ? List.of() : List.copyOf(enumValues);
        allowedRoles = allowedRoles == null ? Set.of() : Set.copyOf(allowedRoles);
        exportAllowedRoles = exportAllowedRoles == null ? Set.of() : Set.copyOf(exportAllowedRoles);
    }

    public boolean isVisibleTo(Set<String> callerRoles) {
        if (allowedRoles.isEmpty()) return true;
        if (callerRoles == null || callerRoles.isEmpty()) return false;
        return callerRoles.stream().anyMatch(allowedRoles::contains);
    }

    public boolean isExportableBy(Set<String> callerRoles) {
        if (!exportable || !isVisibleTo(callerRoles)) return false;
        if (exportAllowedRoles.isEmpty()) return true;
        if (callerRoles == null || callerRoles.isEmpty()) return false;
        return callerRoles.stream().anyMatch(exportAllowedRoles::contains);
    }

    public static Builder builder(String field, String label, FilterDataType type) {
        return new Builder(field, label, type);
    }

    public static final class Builder {
        private final String field;
        private final String label;
        private final FilterDataType type;
        private boolean filterable = true;
        private boolean searchable = false;
        private boolean sortable = true;
        private boolean exportable = true;
        private boolean dateRangeSupported;
        private List<FilterOperator> operators;
        private List<String> enumValues = List.of();
        private DropdownSource dropdownSource;
        private Set<String> allowedRoles = Set.of();
        private Set<String> exportAllowedRoles = Set.of();

        private Builder(String field, String label, FilterDataType type) {
            this.field = field;
            this.label = label;
            this.type = type;
            this.dateRangeSupported = (type == FilterDataType.DATE || type == FilterDataType.DATE_TIME);
        }

        public Builder filterable(boolean filterable) { this.filterable = filterable; return this; }
        public Builder searchable(boolean searchable) { this.searchable = searchable; return this; }
        public Builder sortable(boolean sortable) { this.sortable = sortable; return this; }
        public Builder exportable(boolean exportable) { this.exportable = exportable; return this; }
        public Builder dateRangeSupported(boolean dateRangeSupported) { this.dateRangeSupported = dateRangeSupported; return this; }
        public Builder operators(List<FilterOperator> operators) { this.operators = operators; return this; }
        public Builder enumValues(List<String> enumValues) { this.enumValues = enumValues; return this; }
        public Builder dropdownSource(DropdownSource dropdownSource) { this.dropdownSource = dropdownSource; return this; }
        public Builder allowedRoles(Set<String> allowedRoles) { this.allowedRoles = allowedRoles; return this; }
        public Builder exportAllowedRoles(Set<String> exportAllowedRoles) { this.exportAllowedRoles = exportAllowedRoles; return this; }

        public FieldMetadata build() {
            return new FieldMetadata(
                    field, label, type, filterable, searchable, sortable, exportable,
                    dateRangeSupported, operators, enumValues, dropdownSource, allowedRoles, exportAllowedRoles
            );
        }
    }
}
