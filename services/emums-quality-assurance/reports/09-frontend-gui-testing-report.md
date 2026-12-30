# 09 — Frontend GUI Testing Report

- **Production Build:** `npm run build` (`tsc -b && vite build`) — **PASS (0 errors)**.
- **All 16 listing pages** wired with `UnifiedFilterToolbar` (full-width Master Search + right-aligned `Export ▾` + collapsible `Advanced Search & Filters ▾`).
- **Global container alignment:** widened to `1440px` (`24px` desktop gutter) in `src/main.tsx`.
- **Fixed Defect (`EMUMS-BUG-0007`):** Axios interceptor corrupted binary `Blob` exports into `{}` — fixed in `src/shared/api.ts`.
- **Fixed Defect (`EMUMS-BUG-0008`):** `ApprovalWorkflowsPage` and `DepartmentsPage` decoupled listing/filter state — fixed.
- **Automated browser Playwright E2E:** `NOT_EXECUTED` (`:5173` down; no Playwright suite installed).
