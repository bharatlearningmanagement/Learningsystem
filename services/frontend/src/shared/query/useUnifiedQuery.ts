import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { api, type ApiError } from "../api";
import { useAuthStore } from "../authStore";
import { useTenantStore } from "../tenantStore";
import type {
  DateRangeCondition,
  ExportFormat,
  ExportJobView,
  ExportScope,
  FilterCondition,
  LogicalOperator,
  ResolvedFilterMetadataResponse,
  SavedFilterPresetView,
  SortCondition,
  UnifiedQueryRequest,
  UnifiedQueryResponse,
} from "./types";

interface PersistedState {
  searchText: string;
  searchFields: string[];
  filters: FilterCondition[];
  combinator: LogicalOperator;
  dateRange: DateRangeCondition | null;
  page: number;
  size: number;
  sort: SortCondition[];
}

export interface UseUnifiedQueryOptions {
  /** Unique page identifier used for persistence and saved presets (e.g. "admin-admissions"). */
  pageKey: string;
  /** Logical module key (e.g. "admissions", "exams", "users"). */
  moduleKey: string;
  /** Backend resource key matching metadata (e.g. "admissions"). */
  resourceKey: string;
  /** Base REST endpoint exposing /metadata, /query, /count, /exports (e.g. "/v1/admissions"). */
  endpointBase: string;
  /** Optional query string appended to /query, /count, /exports (e.g. { pendingOnly: true }). */
  extraParams?: Record<string, string | boolean | number | undefined>;
  /** Initial default page size if metadata hasn't loaded yet. */
  initialPageSize?: number;
  /** Whether to automatically fetch data when mounted/filters change (default: true). */
  enabled?: boolean;
  /** Optional export job base endpoint override (default: `${endpointBase}/exports/jobs`). */
  exportJobBase?: string;
}

function readPersisted(key: string): PersistedState | null {
  try {
    const raw = sessionStorage.getItem(key);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<PersistedState>;
    return {
      searchText: typeof parsed.searchText === "string" ? parsed.searchText : "",
      searchFields: Array.isArray(parsed.searchFields) ? parsed.searchFields : [],
      filters: Array.isArray(parsed.filters) ? parsed.filters : [],
      combinator: parsed.combinator === "OR" ? "OR" : "AND",
      dateRange: parsed.dateRange ?? null,
      page: typeof parsed.page === "number" && parsed.page >= 0 ? parsed.page : 0,
      size: typeof parsed.size === "number" && parsed.size > 0 ? parsed.size : 20,
      sort: Array.isArray(parsed.sort) ? parsed.sort : [],
    };
  } catch {
    return null;
  }
}

function sanitizeQueryAgainstMetadata(
  query: UnifiedQueryRequest,
  meta: ResolvedFilterMetadataResponse,
): { sanitized: UnifiedQueryRequest; droppedFields: string[] } {
  const byField = new Map(meta.fields.map((f) => [f.field, f]));
  const dropped: string[] = [];

  const filters = (query.filters ?? []).filter((fc) => {
    const fm = byField.get(fc.field);
    if (!fm || !fm.filterable) {
      dropped.push(fc.field);
      return false;
    }
    return true;
  });

  const searchFields = (query.search?.fields ?? []).filter((f) => {
    const fm = byField.get(f);
    if (!fm || !fm.searchable) {
      dropped.push(f);
      return false;
    }
    return true;
  });

  let dateRange = query.dateRange ?? null;
  if (dateRange && dateRange.field) {
    const fm = byField.get(dateRange.field);
    if (!fm || !fm.dateRangeSupported) {
      dropped.push(dateRange.field);
      dateRange = null;
    }
  }

  const sort = (query.sort ?? []).filter((s) => {
    const fm = byField.get(s.field);
    if (!fm || !fm.sortable) {
      dropped.push(s.field);
      return false;
    }
    return true;
  });

  return {
    sanitized: {
      search: query.search?.text ? { text: query.search.text, fields: searchFields.length > 0 ? searchFields : undefined } : null,
      filters,
      combinator: query.combinator === "OR" && meta.allowOrCombinator ? "OR" : "AND",
      dateRange,
      pagination: query.pagination,
      sort,
    },
    droppedFields: Array.from(new Set(dropped)),
  };
}

function parseFilenameFromDisposition(disposition?: string | null, fallback = "export.dat"): string {
  if (!disposition) return fallback;
  const match = /filename="?([^";]+)"?/i.exec(disposition);
  return match?.[1] ?? fallback;
}

function triggerBlobDownload(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1500);
}

export function useUnifiedQuery<T extends Record<string, any>>(opts: UseUnifiedQueryOptions) {
  const userId = useAuthStore((s) => s.userId ?? "anon");
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId ?? "global");
  const storageKey = `emums-uq:${userId}:${activeUniversityId}:${opts.pageKey}`;
  const enabled = opts.enabled ?? true;
  const extraParamsJson = JSON.stringify(opts.extraParams ?? {});

  const initial = useMemo(() => readPersisted(storageKey), [storageKey]);
  const [metadata, setMetadata] = useState<ResolvedFilterMetadataResponse | null>(null);
  const [searchInput, setSearchInput] = useState<string>(initial?.searchText ?? "");
  const [searchText, setSearchText] = useState<string>(initial?.searchText ?? "");
  const [searchFields, setSearchFields] = useState<string[]>(initial?.searchFields ?? []);
  const [filters, setFilters] = useState<FilterCondition[]>(initial?.filters ?? []);
  const [combinator, setCombinator] = useState<LogicalOperator>(initial?.combinator ?? "AND");
  const [dateRange, setDateRange] = useState<DateRangeCondition | null>(initial?.dateRange ?? null);
  const [page, setPage] = useState<number>(initial?.page ?? 0);
  const [size, setSize] = useState<number>(initial?.size ?? opts.initialPageSize ?? 20);
  const [sort, setSort] = useState<SortCondition[]>(initial?.sort ?? []);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);

  const [rows, setRows] = useState<T[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [queryDigest, setQueryDigest] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [exporting, setExporting] = useState(false);
  const [exportStatus, setExportStatus] = useState<ExportJobView | null>(null);
  const [presets, setPresets] = useState<SavedFilterPresetView[]>([]);
  const [activePresetId, setActivePresetId] = useState<string | null>(null);

  const defaultAppliedRef = useRef<string>("");
  const prevStorageKeyRef = useRef<string>(storageKey);
  const fetchCounterRef = useRef(0);

  // Reset state when user or active tenant changes to prevent stale tenant-specific filters
  useEffect(() => {
    if (prevStorageKeyRef.current !== storageKey) {
      prevStorageKeyRef.current = storageKey;
      const next = readPersisted(storageKey);
      setSearchInput(next?.searchText ?? "");
      setSearchText(next?.searchText ?? "");
      setSearchFields(next?.searchFields ?? []);
      setFilters(next?.filters ?? []);
      setCombinator(next?.combinator ?? "AND");
      setDateRange(next?.dateRange ?? null);
      setPage(next?.page ?? 0);
      setSize(next?.size ?? opts.initialPageSize ?? 20);
      setSort(next?.sort ?? []);
      setSelectedIds([]);
      setActivePresetId(null);
      setMetadata(null);
    }
  }, [storageKey, opts.initialPageSize]);

  // Persist active query state per (user, tenant, page)
  useEffect(() => {
    const payload: PersistedState = {
      searchText,
      searchFields,
      filters,
      combinator,
      dateRange,
      page,
      size,
      sort,
    };
    try {
      sessionStorage.setItem(storageKey, JSON.stringify(payload));
    } catch {
      // ignore quota failures
    }
  }, [storageKey, searchText, searchFields, filters, combinator, dateRange, page, size, sort]);

  // Debounce global search input
  useEffect(() => {
    const delay = metadata?.searchDebounceMs ?? 300;
    const t = window.setTimeout(() => {
      if (searchInput !== searchText) {
        setSearchText(searchInput);
        setPage(0);
      }
    }, delay);
    return () => window.clearTimeout(t);
  }, [searchInput, searchText, metadata?.searchDebounceMs]);

  // Load metadata & sanitize any restored query fields
  useEffect(() => {
    if (!enabled) return;
    let cancelled = false;
    api
      .get<ResolvedFilterMetadataResponse>(`${opts.endpointBase}/metadata`)
      .then((res) => {
        if (cancelled) return;
        const meta = res.data;
        setMetadata(meta);
        const currentCheck = sanitizeQueryAgainstMetadata(
          {
            search: searchText ? { text: searchText, fields: searchFields } : null,
            filters,
            combinator,
            dateRange,
            sort,
          },
          meta,
        );
        if (currentCheck.droppedFields.length > 0) {
          setFilters(currentCheck.sanitized.filters ?? []);
          setDateRange(currentCheck.sanitized.dateRange ?? null);
          setSort(currentCheck.sanitized.sort ?? []);
          setSearchFields(currentCheck.sanitized.search?.fields ?? []);
          setNotice(`Removed unavailable filter field(s): ${currentCheck.droppedFields.join(", ")}`);
        }
      })
      .catch(() => {
        if (!cancelled) setMetadata(null);
      });
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [opts.endpointBase, storageKey, enabled]);

  // Load saved filter presets for this page
  const loadPresets = useCallback(async () => {
    if (!enabled) return;
    try {
      const res = await api.get<SavedFilterPresetView[]>("/v1/saved-filters", {
        params: { pageKey: opts.pageKey },
      });
      const list = Array.isArray(res.data) ? res.data : [];
      setPresets(list);
      // Apply default preset once on initial clean load (when no persisted filters exist)
      if (defaultAppliedRef.current !== storageKey) {
        defaultAppliedRef.current = storageKey;
        const hasPersisted = Boolean(
          initial &&
            (initial.searchText ||
              initial.filters.length > 0 ||
              initial.dateRange ||
              initial.sort.length > 0),
        );
        const defaultPreset = list.find((p) => p.isDefault && p.ownedByCaller);
        if (!hasPersisted && defaultPreset && metadata) {
          const { sanitized } = sanitizeQueryAgainstMetadata(defaultPreset.query ?? {}, metadata);
          setSearchInput(sanitized.search?.text ?? "");
          setSearchText(sanitized.search?.text ?? "");
          setSearchFields(sanitized.search?.fields ?? []);
          setFilters(sanitized.filters ?? []);
          setCombinator(sanitized.combinator ?? "AND");
          setDateRange(sanitized.dateRange ?? null);
          setSort(sanitized.sort ?? []);
          setActivePresetId(defaultPreset.id);
        }
      }
    } catch {
      // Saved presets are optional enhancement; avoid blocking main listing
      setPresets([]);
    }
  }, [enabled, opts.pageKey, storageKey, initial, metadata]);

  useEffect(() => {
    if (metadata) {
      void loadPresets();
    }
  }, [metadata, loadPresets]);

  const queryRequest: UnifiedQueryRequest = useMemo(
    () => ({
      search: searchText.trim()
        ? { text: searchText.trim(), fields: searchFields.length > 0 ? searchFields : undefined }
        : null,
      filters,
      combinator,
      dateRange,
      pagination: { page, size },
      sort,
    }),
    [searchText, searchFields, filters, combinator, dateRange, page, size, sort],
  );

  const executeFetch = useCallback(async () => {
    if (!enabled) return;
    const reqId = ++fetchCounterRef.current;
    setLoading(true);
    setError("");
    try {
      const extraParams = JSON.parse(extraParamsJson);
      const res = await api.post<UnifiedQueryResponse<T>>(
        `${opts.endpointBase}/query`,
        queryRequest,
        { params: extraParams },
      );
      if (reqId !== fetchCounterRef.current) return;
      const data = res.data;
      setRows(Array.isArray(data?.content) ? data.content : []);
      setTotalElements(data?.totalElements ?? 0);
      setTotalPages(data?.totalPages ?? 0);
      setQueryDigest(data?.queryDigest ?? "");
    } catch (err) {
      if (reqId !== fetchCounterRef.current) return;
      const apiErr = err as ApiError;
      setError(apiErr?.message || "Failed to load filtered records");
    } finally {
      if (reqId === fetchCounterRef.current) {
        setLoading(false);
      }
    }
  }, [enabled, opts.endpointBase, queryRequest, extraParamsJson]);

  useEffect(() => {
    void executeFetch();
  }, [executeFetch]);

  const submitSearchNow = useCallback((value?: string) => {
    const next = value !== undefined ? value : searchInput;
    setSearchInput(next);
    setSearchText(next);
    setPage(0);
  }, [searchInput]);

  const applyFilters = useCallback((nextFilters: FilterCondition[], nextCombinator?: LogicalOperator) => {
    setFilters(nextFilters);
    if (nextCombinator) setCombinator(nextCombinator);
    setPage(0);
  }, []);

  const upsertQuickFilter = useCallback((field: string, operator: FilterCondition["operator"], value: unknown) => {
    setFilters((prev) => {
      const rest = prev.filter((f) => f.field !== field);
      if (value === "" || value === null || value === undefined || value === "ALL") {
        return rest;
      }
      return [...rest, { field, operator, value }];
    });
    setPage(0);
  }, []);

  const applyDateRange = useCallback((next: DateRangeCondition | null) => {
    setDateRange(next);
    setPage(0);
  }, []);

  const applySort = useCallback((field: string, direction: "ASC" | "DESC") => {
    setSort(field ? [{ field, direction }] : []);
    setPage(0);
  }, []);

  const clearAll = useCallback(() => {
    setSearchInput("");
    setSearchText("");
    setSearchFields([]);
    setFilters([]);
    setCombinator("AND");
    setDateRange(null);
    setSort([]);
    setPage(0);
    setSelectedIds([]);
    setActivePresetId(null);
    setNotice("");
  }, []);

  const applyPreset = useCallback(
    (preset: SavedFilterPresetView) => {
      if (!metadata) {
        setSearchInput(preset.query?.search?.text ?? "");
        setSearchText(preset.query?.search?.text ?? "");
        setFilters(preset.query?.filters ?? []);
        setCombinator(preset.query?.combinator ?? "AND");
        setDateRange(preset.query?.dateRange ?? null);
        setSort(preset.query?.sort ?? []);
      } else {
        const { sanitized, droppedFields } = sanitizeQueryAgainstMetadata(preset.query ?? {}, metadata);
        setSearchInput(sanitized.search?.text ?? "");
        setSearchText(sanitized.search?.text ?? "");
        setSearchFields(sanitized.search?.fields ?? []);
        setFilters(sanitized.filters ?? []);
        setCombinator(sanitized.combinator ?? "AND");
        setDateRange(sanitized.dateRange ?? null);
        setSort(sanitized.sort ?? []);
        if (droppedFields.length > 0) {
          setNotice(`Preset loaded; skipped unavailable field(s): ${droppedFields.join(", ")}`);
        } else {
          setNotice(`Loaded saved filter "${preset.presetName}"`);
        }
      }
      setPage(0);
      setActivePresetId(preset.id);
    },
    [metadata],
  );

  const savePreset = useCallback(
    async (name: string, isDefault: boolean, isShared: boolean) => {
      const res = await api.post<SavedFilterPresetView>("/v1/saved-filters", {
        moduleKey: opts.moduleKey,
        pageKey: opts.pageKey,
        resourceKey: opts.resourceKey,
        presetName: name,
        query: {
          search: queryRequest.search,
          filters: queryRequest.filters,
          combinator: queryRequest.combinator,
          dateRange: queryRequest.dateRange,
          sort: queryRequest.sort,
        },
        isDefault,
        isShared,
        sharedWithRoles: [],
      });
      await loadPresets();
      setActivePresetId(res.data.id);
      setNotice(`Saved filter "${res.data.presetName}"`);
      return res.data;
    },
    [opts.moduleKey, opts.pageKey, opts.resourceKey, queryRequest, loadPresets],
  );

  const updatePreset = useCallback(
    async (preset: SavedFilterPresetView, name: string, isDefault: boolean, isShared: boolean) => {
      const res = await api.put<SavedFilterPresetView>(`/v1/saved-filters/${preset.id}`, {
        moduleKey: opts.moduleKey,
        pageKey: opts.pageKey,
        resourceKey: opts.resourceKey,
        presetName: name,
        query: {
          search: queryRequest.search,
          filters: queryRequest.filters,
          combinator: queryRequest.combinator,
          dateRange: queryRequest.dateRange,
          sort: queryRequest.sort,
        },
        isDefault,
        isShared,
        sharedWithRoles: preset.sharedWithRoles ?? [],
      });
      await loadPresets();
      setNotice(`Updated saved filter "${res.data.presetName}"`);
      return res.data;
    },
    [opts.moduleKey, opts.pageKey, opts.resourceKey, queryRequest, loadPresets],
  );

  const deletePreset = useCallback(
    async (presetId: string) => {
      await api.delete(`/v1/saved-filters/${presetId}`);
      if (activePresetId === presetId) setActivePresetId(null);
      await loadPresets();
      setNotice("Saved filter deleted");
    },
    [activePresetId, loadPresets],
  );

  const setDefaultPreset = useCallback(
    async (presetId: string) => {
      await api.post(`/v1/saved-filters/${presetId}/default`);
      await loadPresets();
      setNotice("Default filter preset updated");
    },
    [loadPresets],
  );

  const runExport = useCallback(
    async (params: { format: ExportFormat; scope: ExportScope; columns?: string[]; async?: boolean }) => {
      setExporting(true);
      setError("");
      setExportStatus(null);
      try {
        const extraParams = JSON.parse(extraParamsJson);
        const res = await api.post(
          `${opts.endpointBase}/exports`,
          {
            format: params.format,
            scope: params.scope,
            query: queryRequest,
            columns: params.columns && params.columns.length > 0 ? params.columns : undefined,
            selectedIds: params.scope === "SELECTED" ? selectedIds : undefined,
            async: params.async ?? false,
          },
          { params: extraParams, responseType: "blob" },
        );

        const contentType = String(res.headers["content-type"] ?? "");
        if (res.status === 202 || contentType.includes("application/json")) {
          const text = await (res.data as Blob).text();
          const job = JSON.parse(text) as ExportJobView;
          setExportStatus(job);
          setNotice(`Export job queued (${job.totalRecords} records). Checking status...`);
          // Poll until completed
          const jobBase = opts.exportJobBase ?? `${opts.endpointBase}/exports/jobs`;
          for (let attempt = 0; attempt < 30; attempt++) {
            await new Promise((r) => window.setTimeout(r, 1200));
            const poll = await api.get<ExportJobView>(`${jobBase}/${job.jobId}`);
            setExportStatus(poll.data);
            if (poll.data.status === "COMPLETED") {
              const dl = await api.get(`${jobBase}/${job.jobId}/download`, { responseType: "blob" });
              const fname = parseFilenameFromDisposition(
                dl.headers["content-disposition"],
                poll.data.fileName ?? `${opts.resourceKey}.${params.format.toLowerCase()}`,
              );
              triggerBlobDownload(dl.data as Blob, fname);
              setNotice(`Export downloaded: ${fname} (${poll.data.totalRecords} records)`);
              return;
            }
            if (poll.data.status === "FAILED") {
              setError(poll.data.errorMessage || "Export job failed");
              return;
            }
          }
          setNotice("Export job is still processing in the background.");
          return;
        }

        const ext = params.format.toLowerCase();
        const fileName = parseFilenameFromDisposition(
          res.headers["content-disposition"],
          `${opts.resourceKey}_${params.scope.toLowerCase()}.${ext}`,
        );
        const recCount = res.headers["x-export-record-count"];
        triggerBlobDownload(res.data as Blob, fileName);
        setNotice(`Exported ${recCount ? `${recCount} record(s) to ` : ""}${fileName}`);
      } catch (err) {
        const blobErr = (err as any)?.response?.data;
        if (blobErr instanceof Blob) {
          try {
            const parsed = JSON.parse(await blobErr.text());
            setError(parsed.message || parsed.detail || "Export failed");
            return;
          } catch {
            // fall through
          }
        }
        setError((err as ApiError)?.message || "Export failed");
      } finally {
        setExporting(false);
      }
    },
    [opts.endpointBase, opts.exportJobBase, opts.resourceKey, queryRequest, selectedIds, extraParamsJson],
  );

  const toggleSelectId = useCallback((id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  }, []);

  const toggleSelectAllOnPage = useCallback((ids: string[]) => {
    setSelectedIds((prev) => {
      const allSelected = ids.length > 0 && ids.every((id) => prev.includes(id));
      if (allSelected) return prev.filter((id) => !ids.includes(id));
      return Array.from(new Set([...prev, ...ids]));
    });
  }, []);

  return {
    metadata,
    rows,
    totalElements,
    totalPages,
    queryDigest,
    loading,
    error,
    setError,
    notice,
    setNotice,
    exporting,
    exportStatus,
    searchInput,
    setSearchInput,
    searchText,
    searchFields,
    setSearchFields,
    submitSearchNow,
    filters,
    combinator,
    applyFilters,
    upsertQuickFilter,
    dateRange,
    applyDateRange,
    page,
    setPage,
    size,
    setSize: (nextSize: number) => {
      setSize(nextSize);
      setPage(0);
    },
    sort,
    applySort,
    selectedIds,
    setSelectedIds,
    toggleSelectId,
    toggleSelectAllOnPage,
    clearAll,
    refresh: executeFetch,
    presets,
    activePresetId,
    applyPreset,
    savePreset,
    updatePreset,
    deletePreset,
    setDefaultPreset,
    runExport,
    queryRequest,
  };
}
