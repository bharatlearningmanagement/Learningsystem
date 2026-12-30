import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  CircularProgress,
  Container,
  FormControlLabel,
  MenuItem,
  Paper,
  Stack,
  Switch,
  Tab,
  Tabs,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import PageGuideCard from "./PageGuideCard";
import SmartCodeAutocomplete from "../../shared/SmartCodeAutocomplete";
import PaginationBar from "./PaginationBar";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type UniversityType =
  | "PUBLIC"
  | "PRIVATE"
  | "DEEMED"
  | "CENTRAL"
  | "STATE"
  | "AUTONOMOUS"
  | "OPEN"
  | "OTHER";

type UniversityStatus = "ACTIVE" | "INACTIVE";

type University = {
  id: string;
  organisationId: string;
  code: string;
  name: string;
  shortName: string | null;
  legalName: string | null;
  universityType: UniversityType;
  establishedYear: number | null;
  accreditationBody: string | null;
  accreditationGrade: string | null;
  registrationNumber: string | null;
  websiteUrl: string | null;
  email: string | null;
  phone: string | null;
  addressLine1: string | null;
  addressLine2: string | null;
  city: string | null;
  state: string | null;
  postalCode: string | null;
  country: string | null;
  timezone: string;
  isDefault: boolean;
  status: UniversityStatus;
  createdAt: string;
  updatedAt: string;
  version: number;
};

type Branding = {
  universityId: string;
  displayTitle: string | null;
  tagline: string | null;
  logoUrl: string | null;
  bannerUrl: string | null;
  emblemUrl: string | null;
  faviconUrl: string | null;
  primaryColor: string;
  secondaryColor: string;
  accentColor: string;
  documentHeaderText: string | null;
  documentFooterText: string | null;
  admitCardFooterNote: string | null;
  marksheetFooterNote: string | null;
  signatoryName: string | null;
  signatoryDesignation: string | null;
  supportEmail: string | null;
  supportPhone: string | null;
  updatedAt: string;
  version: number;
};

type AuditLog = {
  id: string;
  actorId: string;
  action: string;
  correlationId: string | null;
  occurredAt: string;
};

type PageResponse<T> = {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
};

type UniversityForm = {
  code: string;
  name: string;
  shortName: string;
  legalName: string;
  universityType: UniversityType;
  establishedYear: string;
  accreditationBody: string;
  accreditationGrade: string;
  registrationNumber: string;
  websiteUrl: string;
  email: string;
  phone: string;
  addressLine1: string;
  addressLine2: string;
  city: string;
  state: string;
  postalCode: string;
  country: string;
  timezone: string;
  isDefault: boolean;
};

type BrandingForm = {
  displayTitle: string;
  tagline: string;
  logoUrl: string;
  bannerUrl: string;
  emblemUrl: string;
  faviconUrl: string;
  primaryColor: string;
  secondaryColor: string;
  accentColor: string;
  documentHeaderText: string;
  documentFooterText: string;
  admitCardFooterNote: string;
  marksheetFooterNote: string;
  signatoryName: string;
  signatoryDesignation: string;
  supportEmail: string;
  supportPhone: string;
};

const UNIVERSITY_TYPES: UniversityType[] = [
  "PUBLIC",
  "PRIVATE",
  "DEEMED",
  "CENTRAL",
  "STATE",
  "AUTONOMOUS",
  "OPEN",
  "OTHER",
];

const sectionSx = {
  py: { xs: 2.5, sm: 3.5 },
  px: { xs: 2.5, sm: 4 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

const emptyUniversityForm = (): UniversityForm => ({
  code: "",
  name: "",
  shortName: "",
  legalName: "",
  universityType: "PUBLIC",
  establishedYear: "",
  accreditationBody: "",
  accreditationGrade: "",
  registrationNumber: "",
  websiteUrl: "",
  email: "",
  phone: "",
  addressLine1: "",
  addressLine2: "",
  city: "",
  state: "",
  postalCode: "",
  country: "",
  timezone: "UTC",
  isDefault: false,
});

const toUniversityForm = (u: University): UniversityForm => ({
  code: u.code,
  name: u.name,
  shortName: u.shortName ?? "",
  legalName: u.legalName ?? "",
  universityType: u.universityType,
  establishedYear: u.establishedYear != null ? String(u.establishedYear) : "",
  accreditationBody: u.accreditationBody ?? "",
  accreditationGrade: u.accreditationGrade ?? "",
  registrationNumber: u.registrationNumber ?? "",
  websiteUrl: u.websiteUrl ?? "",
  email: u.email ?? "",
  phone: u.phone ?? "",
  addressLine1: u.addressLine1 ?? "",
  addressLine2: u.addressLine2 ?? "",
  city: u.city ?? "",
  state: u.state ?? "",
  postalCode: u.postalCode ?? "",
  country: u.country ?? "",
  timezone: u.timezone,
  isDefault: u.isDefault,
});

const toBrandingForm = (b: Branding): BrandingForm => ({
  displayTitle: b.displayTitle ?? "",
  tagline: b.tagline ?? "",
  logoUrl: b.logoUrl ?? "",
  bannerUrl: b.bannerUrl ?? "",
  emblemUrl: b.emblemUrl ?? "",
  faviconUrl: b.faviconUrl ?? "",
  primaryColor: b.primaryColor,
  secondaryColor: b.secondaryColor,
  accentColor: b.accentColor,
  documentHeaderText: b.documentHeaderText ?? "",
  documentFooterText: b.documentFooterText ?? "",
  admitCardFooterNote: b.admitCardFooterNote ?? "",
  marksheetFooterNote: b.marksheetFooterNote ?? "",
  signatoryName: b.signatoryName ?? "",
  signatoryDesignation: b.signatoryDesignation ?? "",
  supportEmail: b.supportEmail ?? "",
  supportPhone: b.supportPhone ?? "",
});

const nullIfBlank = (value: string) => (value.trim() ? value.trim() : null);

export default function UniversityMasterPage() {
  const [universities, setUniversities] = useState<University[]>([]);
  const [query] = useState("");
  const [statusFilter] = useState<"" | UniversityStatus>("");
  const [page] = useState(0);
  const [, setTotalPages] = useState(0);
  const [selected, setSelected] = useState<University | null>(null);
  const [creating, setCreating] = useState(false);
  const [activeTab, setActiveTab] = useState<"profile" | "branding" | "audit">("profile");

  const [uniForm, setUniForm] = useState<UniversityForm>(emptyUniversityForm);
  const [branding, setBranding] = useState<Branding | null>(null);
  const [brandingForm, setBrandingForm] = useState<BrandingForm | null>(null);
  const [audits, setAudits] = useState<AuditLog[]>([]);

  const [, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const uq = useUnifiedQuery<University>({
    pageKey: "academic-universities",
    moduleKey: "academic",
    resourceKey: "universities",
    endpointBase: "/v1/academic/universities",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
  });

  const loadList = useCallback(async () => {
    setLoading(true);
    try {
      const { data } = await api.get<PageResponse<University>>("/v1/academic/universities", {
        params: {
          page,
          size: 20,
          status: statusFilter || undefined,
          q: query.trim() || undefined,
        },
      });
      setUniversities(data.content);
      setTotalPages(data.totalPages);
    } catch (reason) {
      setError((reason as ApiError).message || "Universities could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [page, query, statusFilter]);

  useEffect(() => {
    void loadList();
  }, [loadList]);

  const loadDetailExtras = useCallback(async (universityId: string) => {
    try {
      const [brandingRes, auditRes] = await Promise.all([
        api.get<Branding>(`/v1/academic/universities/${universityId}/branding`),
        api.get<PageResponse<AuditLog>>(`/v1/academic/universities/${universityId}/audit-logs`, {
          params: { page: 0, size: 30 },
        }),
      ]);
      setBranding(brandingRes.data);
      setBrandingForm(toBrandingForm(brandingRes.data));
      setAudits(auditRes.data.content);
    } catch (reason) {
      setError((reason as ApiError).message || "University details could not be loaded.");
    }
  }, []);

  const openUniversity = (university: University) => {
    setCreating(false);
    setSelected(university);
    setUniForm(toUniversityForm(university));
    setActiveTab("profile");
    setError("");
    setSuccess("");
    void loadDetailExtras(university.id);
  };

  const startCreate = () => {
    setSelected(null);
    setBranding(null);
    setBrandingForm(null);
    setAudits([]);
    setCreating(true);
    setUniForm(emptyUniversityForm());
    setActiveTab("profile");
    setError("");
    setSuccess("");
  };

  const saveUniversity = async () => {
    if (!uniForm.code.trim() || !uniForm.name.trim() || !uniForm.timezone.trim()) {
      setError("Code, university name, and timezone are required.");
      return;
    }
    const yearValue = uniForm.establishedYear.trim() ? Number(uniForm.establishedYear.trim()) : null;
    if (yearValue !== null && (!Number.isInteger(yearValue) || yearValue < 1000 || yearValue > 2200)) {
      setError("Established year must be an integer between 1000 and 2200.");
      return;
    }

    setBusy(true);
    setError("");
    setSuccess("");
    const commonPayload = {
      code: uniForm.code.trim(),
      name: uniForm.name.trim(),
      shortName: nullIfBlank(uniForm.shortName),
      legalName: nullIfBlank(uniForm.legalName),
      universityType: uniForm.universityType,
      establishedYear: yearValue,
      accreditationBody: nullIfBlank(uniForm.accreditationBody),
      accreditationGrade: nullIfBlank(uniForm.accreditationGrade),
      registrationNumber: nullIfBlank(uniForm.registrationNumber),
      websiteUrl: nullIfBlank(uniForm.websiteUrl),
      email: nullIfBlank(uniForm.email),
      phone: nullIfBlank(uniForm.phone),
      addressLine1: nullIfBlank(uniForm.addressLine1),
      addressLine2: nullIfBlank(uniForm.addressLine2),
      city: nullIfBlank(uniForm.city),
      state: nullIfBlank(uniForm.state),
      postalCode: nullIfBlank(uniForm.postalCode),
      country: nullIfBlank(uniForm.country),
      timezone: uniForm.timezone.trim(),
    };

    try {
      if (creating) {
        const { data } = await api.post<University>("/v1/academic/universities", {
          ...commonPayload,
          isDefault: uniForm.isDefault,
        });
        setCreating(false);
        setSelected(data);
        setUniForm(toUniversityForm(data));
        setSuccess("University created with default branding.");
        await Promise.all([loadList(), loadDetailExtras(data.id)]);
      } else if (selected) {
        const { data } = await api.put<University>(`/v1/academic/universities/${selected.id}`, {
          ...commonPayload,
          version: selected.version,
        });
        setSelected(data);
        setUniForm(toUniversityForm(data));
        setSuccess("University updated.");
        await Promise.all([loadList(), loadDetailExtras(data.id)]);
      }
    } catch (reason) {
      setError((reason as ApiError).message || "University could not be saved.");
    } finally {
      setBusy(false);
    }
  };

  const setAsDefault = async (university: University) => {
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      const { data } = await api.post<University>(
        `/v1/academic/universities/${university.id}/set-default`,
        { version: university.version }
      );
      setSelected(data);
      setUniForm(toUniversityForm(data));
      setSuccess(`${data.name} is now the default university.`);
      await Promise.all([loadList(), loadDetailExtras(data.id)]);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not set default university.");
    } finally {
      setBusy(false);
    }
  };

  const toggleStatus = async (university: University) => {
    const nextStatus: UniversityStatus = university.status === "ACTIVE" ? "INACTIVE" : "ACTIVE";
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      const { data } = await api.post<University>(
        `/v1/academic/universities/${university.id}/status`,
        { version: university.version, status: nextStatus }
      );
      setSelected(data);
      setUniForm(toUniversityForm(data));
      setSuccess(`University ${nextStatus === "ACTIVE" ? "activated" : "deactivated"}.`);
      await Promise.all([loadList(), loadDetailExtras(data.id)]);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not change status.");
    } finally {
      setBusy(false);
    }
  };

  const saveBranding = async () => {
    if (!selected || !branding || !brandingForm) return;
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      const { data } = await api.put<Branding>(
        `/v1/academic/universities/${selected.id}/branding`,
        {
          version: branding.version,
          displayTitle: nullIfBlank(brandingForm.displayTitle),
          tagline: nullIfBlank(brandingForm.tagline),
          logoUrl: nullIfBlank(brandingForm.logoUrl),
          bannerUrl: nullIfBlank(brandingForm.bannerUrl),
          emblemUrl: nullIfBlank(brandingForm.emblemUrl),
          faviconUrl: nullIfBlank(brandingForm.faviconUrl),
          primaryColor: brandingForm.primaryColor.trim(),
          secondaryColor: brandingForm.secondaryColor.trim(),
          accentColor: brandingForm.accentColor.trim(),
          documentHeaderText: nullIfBlank(brandingForm.documentHeaderText),
          documentFooterText: nullIfBlank(brandingForm.documentFooterText),
          admitCardFooterNote: nullIfBlank(brandingForm.admitCardFooterNote),
          marksheetFooterNote: nullIfBlank(brandingForm.marksheetFooterNote),
          signatoryName: nullIfBlank(brandingForm.signatoryName),
          signatoryDesignation: nullIfBlank(brandingForm.signatoryDesignation),
          supportEmail: nullIfBlank(brandingForm.supportEmail),
          supportPhone: nullIfBlank(brandingForm.supportPhone),
        }
      );
      setBranding(data);
      setBrandingForm(toBrandingForm(data));
      setSuccess("University branding saved.");
      await loadDetailExtras(selected.id);
    } catch (reason) {
      setError((reason as ApiError).message || "Branding could not be saved.");
    } finally {
      setBusy(false);
    }
  };

  const updateUniField = <K extends keyof UniversityForm>(key: K, value: UniversityForm[K]) => {
    setUniForm((prev) => ({ ...prev, [key]: value }));
  };

  const updateBrandField = <K extends keyof BrandingForm>(key: K, value: BrandingForm[K]) => {
    setBrandingForm((prev) => (prev ? { ...prev, [key]: value } : prev));
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box
          sx={{
            py: { xs: 2.5, sm: 3.5 },
            px: { xs: 2.5, sm: 4 },
            borderRadius: 4,
            border: "none",
            background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)", color: "#FFFFFF", boxShadow: "0 10px 28px rgba(24,24,27,.16)",
          }}
        >
          <Stack
            direction={{ xs: "column", sm: "row" }}
            spacing={2}
            sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}
          >
            <Box>
              <Typography
                variant="overline"
                sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}
              >
                Academic Master Data · Step 1
              </Typography>
              <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
                University Master & Branding
              </Typography>
              <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
                Configure canonical university records, accreditation details, visual identity, and official document headers/footers.
              </Typography>
            </Box>
            <Button variant="contained" onClick={startCreate} disabled={busy}>
              Add university
            </Button>
          </Stack>
        </Box>

        <PageGuideCard
          title="How University Master & Branding Works"
          purpose="Configure canonical university records, accreditation details, visual identity, logos, banners, colors, and official document headers/footers."
          rules="Only Platform Administrators can create, activate, suspend, or change default university tenants. Branding updates immediately reflect in the portal header and footer."
        />

        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Paper component="section" sx={sectionSx} aria-labelledby="university-list-heading">
          <Stack spacing={2}>
            <Typography id="university-list-heading" variant="h6">
              Universities ({uq.totalElements})
            </Typography>
            <UnifiedFilterToolbar
              metadata={uq.metadata}
              searchInput={uq.searchInput}
              onSearchInputChange={uq.setSearchInput}
              onSearchSubmit={uq.submitSearchNow}
              filters={uq.filters}
              combinator={uq.combinator}
              onApplyFilters={uq.applyFilters}
              dateRange={uq.dateRange}
              onApplyDateRange={uq.applyDateRange}
              sort={uq.sort}
              onApplySort={uq.applySort}
              totalElements={uq.totalElements}
              selectedCount={uq.selectedIds.length}
              loading={uq.loading}
              exporting={uq.exporting}
              error={uq.error}
              notice={uq.notice}
              onDismissError={() => uq.setError("")}
              onDismissNotice={() => uq.setNotice("")}
              onClearAll={uq.clearAll}
              onRefresh={() => {
                void uq.refresh();
                void loadList();
              }}
              presets={uq.presets}
              activePresetId={uq.activePresetId}
              onApplyPreset={uq.applyPreset}
              onSavePreset={uq.savePreset}
              onDeletePreset={uq.deletePreset}
              onSetDefaultPreset={uq.setDefaultPreset}
              onExport={uq.runExport}
              placeholder="Search university name, code, city, status..."
            />

            {uq.loading ? (
              <Box sx={{ py: 3, display: "flex", justifyContent: "center" }}>
                <CircularProgress size={28} aria-label="Loading universities" />
              </Box>
            ) : uq.rows.length === 0 ? (
              <Typography color="text.secondary">
                No universities match the current search and filter criteria.
              </Typography>
            ) : (
              <Stack spacing={1.25}>
                {uq.rows.map((uni) => (
                  <Box
                    key={uni.id}
                    sx={{
                      p: 2,
                      border: 1,
                      borderColor: selected?.id === uni.id || uq.selectedIds.includes(uni.id) ? "primary.main" : "divider",
                      borderRadius: 2,
                    }}
                  >
                    <Stack
                      direction={{ xs: "column", sm: "row" }}
                      spacing={1.5}
                      sx={{ alignItems: { sm: "center" } }}
                    >
                      <Checkbox
                        size="small"
                        checked={uq.selectedIds.includes(uni.id)}
                        onChange={() => uq.toggleSelectId(uni.id)}
                        slotProps={{ input: { "aria-label": `Select ${uni.code}` } }}
                      />
                      <Box sx={{ flexGrow: 1, overflowWrap: "anywhere" }}>
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                          <Typography sx={{ fontWeight: 700 }}>{uni.name}</Typography>
                          <Chip size="small" label={uni.code} variant="outlined" />
                          {uni.isDefault && <Chip size="small" color="primary" label="Default" />}
                          <Chip
                            size="small"
                            color={uni.status === "ACTIVE" ? "success" : "default"}
                            label={uni.status}
                          />
                        </Stack>
                        <Typography variant="body2" color="text.secondary">
                          {uni.universityType} · {uni.timezone}
                          {uni.city || uni.country
                            ? ` · ${[uni.city, uni.state, uni.country].filter(Boolean).join(", ")}`
                            : ""}
                          {uni.accreditationBody
                            ? ` · ${uni.accreditationBody}${uni.accreditationGrade ? ` (${uni.accreditationGrade})` : ""}`
                            : ""}
                        </Typography>
                      </Box>
                      <Button size="small" onClick={() => openUniversity(uni)}>
                        Manage
                      </Button>
                    </Stack>
                  </Box>
                ))}
              </Stack>
            )}

            <PaginationBar
              totalItems={uq.totalElements}
              page={uq.page}
              pageSize={uq.size}
              onPageChange={uq.setPage}
              onPageSizeChange={uq.setSize}
              pageSizeOptions={[10, 20, 50, 100]}
            />
          </Stack>
        </Paper>

        {(creating || selected) && (
          <Paper component="section" sx={sectionSx}>
            <Stack spacing={2.5}>
              <Stack
                direction={{ xs: "column", sm: "row" }}
                spacing={1}
                sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}
              >
                <Typography variant="h6">
                  {creating ? "Create university" : `${selected?.name} (${selected?.code})`}
                </Typography>
                <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap" }}>
                  {!creating && selected && !selected.isDefault && selected.status === "ACTIVE" && (
                    <Button size="small" disabled={busy} onClick={() => void setAsDefault(selected)}>
                      Set as default
                    </Button>
                  )}
                  {!creating && selected && (
                    <Button
                      size="small"
                      color={selected.status === "ACTIVE" ? "warning" : "success"}
                      disabled={busy || (selected.isDefault && selected.status === "ACTIVE")}
                      onClick={() => void toggleStatus(selected)}
                    >
                      {selected.status === "ACTIVE" ? "Deactivate" : "Activate"}
                    </Button>
                  )}
                  <Button
                    size="small"
                    disabled={busy}
                    onClick={() => {
                      setCreating(false);
                      setSelected(null);
                      setBranding(null);
                      setBrandingForm(null);
                    }}
                  >
                    Close
                  </Button>
                </Stack>
              </Stack>

              {!creating && (
                <Tabs
                  value={activeTab}
                  onChange={(_, value) => setActiveTab(value)}
                  aria-label="University management tabs"
                >
                  <Tab value="profile" label="Master profile" />
                  <Tab value="branding" label="Branding & documents" />
                  <Tab value="audit" label="Audit history" />
                </Tabs>
              )}

              {(creating || activeTab === "profile") && (
                <Stack spacing={2}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <SmartCodeAutocomplete
                      required
                      label="University code"
                      placeholder="e.g. NTU-01"
                      value={uniForm.code}
                      maxLength={30}
                      sx={{ minWidth: { sm: 240 } }}
                      excludeId={!creating ? selected?.id ?? null : null}
                      options={universities.map((u) => ({ id: u.id, code: u.code, name: u.name }))}
                      helperText="Unique code (e.g., NTU-01)"
                      onChange={(nextCode) => updateUniField("code", nextCode)}
                    />
                    <TextField
                      required
                      fullWidth
                      label="University name"
                      value={uniForm.name}
                      onChange={(e) => updateUniField("name", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="Short name"
                      value={uniForm.shortName}
                      onChange={(e) => updateUniField("shortName", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Legal registered name"
                      value={uniForm.legalName}
                      onChange={(e) => updateUniField("legalName", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      select
                      required
                      fullWidth
                      label="University type"
                      value={uniForm.universityType}
                      onChange={(e) => updateUniField("universityType", e.target.value as UniversityType)}
                    >
                      {UNIVERSITY_TYPES.map((type) => (
                        <MenuItem key={type} value={type}>{type}</MenuItem>
                      ))}
                    </TextField>
                    <TextField
                      fullWidth
                      label="Established year"
                      type="number"
                      value={uniForm.establishedYear}
                      onChange={(e) => updateUniField("establishedYear", e.target.value)}
                    />
                    <TextField
                      required
                      fullWidth
                      label="IANA Timezone"
                      placeholder="Asia/Kolkata"
                      value={uniForm.timezone}
                      onChange={(e) => updateUniField("timezone", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="Accreditation body"
                      placeholder="e.g., NAAC / UGC"
                      value={uniForm.accreditationBody}
                      onChange={(e) => updateUniField("accreditationBody", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Accreditation grade"
                      placeholder="e.g., A++"
                      value={uniForm.accreditationGrade}
                      onChange={(e) => updateUniField("accreditationGrade", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Registration number"
                      value={uniForm.registrationNumber}
                      onChange={(e) => updateUniField("registrationNumber", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="Website URL"
                      placeholder="https://university.edu"
                      value={uniForm.websiteUrl}
                      onChange={(e) => updateUniField("websiteUrl", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Official email"
                      type="email"
                      value={uniForm.email}
                      onChange={(e) => updateUniField("email", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Official phone"
                      value={uniForm.phone}
                      onChange={(e) => updateUniField("phone", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="Address line 1"
                      value={uniForm.addressLine1}
                      onChange={(e) => updateUniField("addressLine1", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Address line 2"
                      value={uniForm.addressLine2}
                      onChange={(e) => updateUniField("addressLine2", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="City"
                      value={uniForm.city}
                      onChange={(e) => updateUniField("city", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="State / Province"
                      value={uniForm.state}
                      onChange={(e) => updateUniField("state", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Postal code"
                      value={uniForm.postalCode}
                      onChange={(e) => updateUniField("postalCode", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Country"
                      value={uniForm.country}
                      onChange={(e) => updateUniField("country", e.target.value)}
                    />
                  </Stack>

                  {creating && (
                    <FormControlLabel
                      control={
                        <Switch
                          checked={uniForm.isDefault}
                          onChange={(e) => updateUniField("isDefault", e.target.checked)}
                        />
                      }
                      label="Set as default university for this organisation"
                    />
                  )}

                  <Stack direction="row" spacing={1}>
                    <Button variant="contained" disabled={busy} onClick={() => void saveUniversity()}>
                      {creating ? "Create university" : "Save changes"}
                    </Button>
                  </Stack>
                </Stack>
              )}

              {!creating && activeTab === "branding" && brandingForm && (
                <Stack spacing={2.5}>
                  <Box
                    sx={{
                      p: 2.5,
                      borderRadius: 2.5,
                      border: `2px solid ${brandingForm.primaryColor}`,
                      bgcolor: "#FFFFFF",
                    }}
                  >
                    <Typography variant="caption" color="text.secondary" sx={{ display: "block", mb: 1 }}>
                      Live document & portal branding preview
                    </Typography>
                    <Box
                      sx={{
                        p: 2,
                        borderRadius: 2,
                        bgcolor: brandingForm.primaryColor,
                        color: "#FFFFFF",
                      }}
                    >
                      <Stack direction="row" spacing={2} sx={{ alignItems: "center" }}>
                        {brandingForm.logoUrl && (
                          <Box
                            component="img"
                            src={brandingForm.logoUrl}
                            alt="Logo preview"
                            sx={{ height: 40, maxWidth: 120, objectFit: "contain", bgcolor: "#FFF", borderRadius: 1, p: 0.5 }}
                          />
                        )}
                        <Box>
                          <Typography variant="h6" sx={{ fontWeight: 700, lineHeight: 1.2 }}>
                            {brandingForm.displayTitle || selected?.name}
                          </Typography>
                          <Typography variant="body2" sx={{ opacity: 0.9 }}>
                            {brandingForm.tagline || brandingForm.documentHeaderText || "Official Examination Platform"}
                          </Typography>
                        </Box>
                      </Stack>
                    </Box>
                    {brandingForm.bannerUrl && (
                      <Box
                        component="img"
                        src={brandingForm.bannerUrl}
                        alt="University banner preview"
                        sx={{
                          mt: 1,
                          width: "100%",
                          maxHeight: 140,
                          objectFit: "cover",
                          borderRadius: 1.5,
                          display: "block",
                        }}
                      />
                    )}
                    <Stack direction="row" spacing={1} sx={{ mt: 1.5, alignItems: "center", flexWrap: "wrap" }}>
                      <Chip size="small" label={`Primary ${brandingForm.primaryColor}`}
                        sx={{ bgcolor: brandingForm.primaryColor, color: "#FFF" }} />
                      <Chip size="small" label={`Secondary ${brandingForm.secondaryColor}`}
                        sx={{ bgcolor: brandingForm.secondaryColor, color: "#FFF" }} />
                      <Chip size="small" label={`Accent ${brandingForm.accentColor}`}
                        sx={{ bgcolor: brandingForm.accentColor, color: "#FFF" }} />
                    </Stack>
                    {(brandingForm.documentFooterText || brandingForm.signatoryName) && (
                      <Box sx={{ mt: 1.5, pt: 1.5, borderTop: 1, borderColor: "divider" }}>
                        <Typography variant="caption" color="text.secondary">
                          {brandingForm.documentFooterText}
                        </Typography>
                        {brandingForm.signatoryName && (
                          <Typography variant="body2" sx={{ mt: 0.5, fontWeight: 600 }}>
                            {brandingForm.signatoryName}
                            {brandingForm.signatoryDesignation ? ` — ${brandingForm.signatoryDesignation}` : ""}
                          </Typography>
                        )}
                      </Box>
                    )}
                  </Box>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="Display title"
                      value={brandingForm.displayTitle}
                      onChange={(e) => updateBrandField("displayTitle", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Tagline"
                      value={brandingForm.tagline}
                      onChange={(e) => updateBrandField("tagline", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="Logo URL"
                      placeholder="https://... or /assets/logo.png"
                      value={brandingForm.logoUrl}
                      onChange={(e) => updateBrandField("logoUrl", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Banner URL"
                      placeholder="https://... or /assets/banner.png"
                      value={brandingForm.bannerUrl}
                      onChange={(e) => updateBrandField("bannerUrl", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Emblem URL"
                      value={brandingForm.emblemUrl}
                      onChange={(e) => updateBrandField("emblemUrl", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Favicon URL"
                      value={brandingForm.faviconUrl}
                      onChange={(e) => updateBrandField("faviconUrl", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="Primary color"
                      value={brandingForm.primaryColor}
                      onChange={(e) => updateBrandField("primaryColor", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Secondary color"
                      value={brandingForm.secondaryColor}
                      onChange={(e) => updateBrandField("secondaryColor", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Accent color"
                      value={brandingForm.accentColor}
                      onChange={(e) => updateBrandField("accentColor", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="Document header text"
                      value={brandingForm.documentHeaderText}
                      onChange={(e) => updateBrandField("documentHeaderText", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Document footer text"
                      value={brandingForm.documentFooterText}
                      onChange={(e) => updateBrandField("documentFooterText", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      multiline
                      minRows={2}
                      label="Admit card footer note"
                      value={brandingForm.admitCardFooterNote}
                      onChange={(e) => updateBrandField("admitCardFooterNote", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      multiline
                      minRows={2}
                      label="Marksheet footer note"
                      value={brandingForm.marksheetFooterNote}
                      onChange={(e) => updateBrandField("marksheetFooterNote", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="Authorised signatory name"
                      value={brandingForm.signatoryName}
                      onChange={(e) => updateBrandField("signatoryName", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Signatory designation"
                      value={brandingForm.signatoryDesignation}
                      onChange={(e) => updateBrandField("signatoryDesignation", e.target.value)}
                    />
                  </Stack>

                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <TextField
                      fullWidth
                      label="Examination support email"
                      type="email"
                      value={brandingForm.supportEmail}
                      onChange={(e) => updateBrandField("supportEmail", e.target.value)}
                    />
                    <TextField
                      fullWidth
                      label="Examination support phone"
                      value={brandingForm.supportPhone}
                      onChange={(e) => updateBrandField("supportPhone", e.target.value)}
                    />
                  </Stack>

                  <Box>
                    <Button variant="contained" disabled={busy} onClick={() => void saveBranding()}>
                      Save branding
                    </Button>
                  </Box>
                </Stack>
              )}

              {!creating && activeTab === "audit" && (
                <Stack spacing={1.25}>
                  {audits.length === 0 ? (
                    <Typography color="text.secondary">No audit events recorded.</Typography>
                  ) : (
                    audits.map((entry) => (
                      <Box
                        key={entry.id}
                        sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2, overflowWrap: "anywhere" }}
                      >
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                          <Chip size="small" label={entry.action} variant="outlined" />
                          <Typography variant="body2">
                            {new Date(entry.occurredAt).toLocaleString()}
                          </Typography>
                        </Stack>
                        <Typography variant="caption" color="text.secondary">
                          Actor: {entry.actorId}
                          {entry.correlationId ? ` · Correlation: ${entry.correlationId}` : ""}
                        </Typography>
                      </Box>
                    ))
                  )}
                </Stack>
              )}
            </Stack>
          </Paper>
        )}
      </Stack>
    </Container>
  );
}