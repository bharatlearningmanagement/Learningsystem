export type FilterOperator =
  | "EQUALS"
  | "NOT_EQUALS"
  | "CONTAINS"
  | "STARTS_WITH"
  | "ENDS_WITH"
  | "IS_EMPTY"
  | "IS_NOT_EMPTY"
  | "GREATER_THAN"
  | "GREATER_THAN_OR_EQUAL"
  | "LESS_THAN"
  | "LESS_THAN_OR_EQUAL"
  | "BETWEEN"
  | "BEFORE"
  | "AFTER"
  | "IN"
  | "TRUE"
  | "FALSE"
  | "IS_TRUE"
  | "IS_FALSE";

export type FilterDataType =
  | "TEXT"
  | "NUMBER"
  | "DATE"
  | "DATE_TIME"
  | "ENUM"
  | "BOOLEAN"
  | "REFERENCE";

export type LogicalOperator = "AND" | "OR";

export type DateRangePreset =
  | "TODAY"
  | "YESTERDAY"
  | "LAST_7_DAYS"
  | "LAST_30_DAYS"
  | "THIS_MONTH"
  | "LAST_MONTH"
  | "THIS_YEAR"
  | "CUSTOM";

export type SortDirection = "ASC" | "DESC";
export type ExportFormat = "CSV" | "XLSX" | "PDF";
export type ExportScope = "CURRENT_PAGE" | "ALL_FILTERED" | "SELECTED" | "ALL_AUTHORISED";

export interface SearchCondition {
  text?: string;
  fields?: string[];
}

export interface FilterCondition {
  field: string;
  operator: FilterOperator;
  value?: unknown;
  valueTo?: unknown;
}

export interface DateRangeCondition {
  field: string;
  from?: string;
  to?: string;
  preset?: DateRangePreset;
  timezone?: string;
}

export interface PaginationCondition {
  page: number;
  size: number;
}

export interface SortCondition {
  field: string;
  direction: SortDirection;
}

export interface UnifiedQueryRequest {
  search?: SearchCondition | null;
  filters?: FilterCondition[];
  combinator?: LogicalOperator;
  dateRange?: DateRangeCondition | null;
  pagination?: PaginationCondition;
  sort?: SortCondition[];
}

export interface UnifiedQueryResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
  appliedSort: SortCondition[];
  queryDigest: string;
  evaluatedAt: string;
}

export interface CountResponse {
  totalElements: number;
  queryDigest: string;
  evaluatedAt: string;
}

export interface ExportRequest {
  format: ExportFormat;
  scope: ExportScope;
  query: UnifiedQueryRequest;
  columns?: string[];
  selectedIds?: string[];
  async?: boolean;
}

export interface ExportJobView {
  jobId: string;
  resourceKey: string;
  format: ExportFormat;
  scope: ExportScope;
  status: string;
  totalRecords: number;
  fileName?: string | null;
  contentType?: string | null;
  sizeBytes?: number | null;
  queryDigest: string;
  requestedBy: string;
  createdAt: string;
  completedAt?: string | null;
  expiresAt?: string | null;
  downloadUrl?: string | null;
  errorMessage?: string | null;
}

export interface DropdownSource {
  endpoint: string;
  valueField: string;
  labelField: string;
  dependsOnField?: string | null;
  filterParam?: string | null;
}

export interface FieldMetadata {
  field: string;
  label: string;
  type: FilterDataType;
  filterable: boolean;
  searchable: boolean;
  sortable: boolean;
  exportable: boolean;
  dateRangeSupported: boolean;
  operators: FilterOperator[];
  enumValues: string[];
  dropdownSource?: DropdownSource | null;
}

export interface ResolvedFilterMetadataResponse {
  resourceKey: string;
  title: string;
  defaultSortField?: string | null;
  defaultSortDirection: SortDirection;
  allowOrCombinator: boolean;
  canExportAllAuthorised: boolean;
  allowedExportFormats: ExportFormat[];
  availableDatePresets: DateRangePreset[];
  defaultPageSize: number;
  maxPageSize: number;
  maxActiveFilters: number;
  searchDebounceMs: number;
  maxExportRows: number;
  defaultTimezone: string;
  fields: FieldMetadata[];
  defaultExportColumns: string[];
}

export interface SavedFilterPresetView {
  id: string;
  ownerUserId: string;
  universityId?: string | null;
  moduleKey: string;
  pageKey: string;
  resourceKey: string;
  presetName: string;
  query: UnifiedQueryRequest;
  isDefault: boolean;
  isShared: boolean;
  ownedByCaller: boolean;
  sharedWithRoles: string[];
  createdAt: string;
  updatedAt: string;
}

export const OPERATOR_LABELS: Record<FilterOperator, string> = {
  EQUALS: "Equals",
  NOT_EQUALS: "Not Equals",
  CONTAINS: "Contains",
  STARTS_WITH: "Starts With",
  ENDS_WITH: "Ends With",
  IS_EMPTY: "Is Empty",
  IS_NOT_EMPTY: "Is Not Empty",
  GREATER_THAN: "Greater Than",
  GREATER_THAN_OR_EQUAL: "Greater Than or Equal",
  LESS_THAN: "Less Than",
  LESS_THAN_OR_EQUAL: "Less Than or Equal",
  BETWEEN: "Between",
  BEFORE: "Before",
  AFTER: "After",
  IN: "In (comma separated)",
  TRUE: "Is True",
  FALSE: "Is False",
  IS_TRUE: "Is True",
  IS_FALSE: "Is False",
};

export const DATE_PRESET_LABELS: Record<DateRangePreset, string> = {
  TODAY: "Today",
  YESTERDAY: "Yesterday",
  LAST_7_DAYS: "Last 7 Days",
  LAST_30_DAYS: "Last 30 Days",
  THIS_MONTH: "This Month",
  LAST_MONTH: "Last Month",
  THIS_YEAR: "This Year",
  CUSTOM: "Custom Range",
};
