import type { FilterCondition } from "../../shared/query/types";

export type InboxTab = "approvals" | "submissions" | "returned" | "history";

/**
 * Reconciles unified query filters with the active Approval Inbox tab while
 * preserving unrelated filters (such as entityType, currentStage, or custom fields).
 */
export function syncApprovalTabFilters(
  existingFilters: FilterCondition[],
  tab: InboxTab,
  currentUserId: string | null | undefined,
): FilterCondition[] {
  const preserved = existingFilters.filter(
    (f) => f.field !== "status" && f.field !== "submittedBy",
  );
  if (tab === "approvals") {
    return [...preserved, { field: "status", operator: "IN", value: ["PENDING", "IN_REVIEW"] }];
  }
  if (tab === "submissions") {
    return currentUserId
      ? [...preserved, { field: "submittedBy", operator: "EQUALS", value: currentUserId }]
      : preserved;
  }
  if (tab === "returned") {
    return [...preserved, { field: "status", operator: "EQUALS", value: "RETURNED" }];
  }
  return [...preserved, { field: "status", operator: "IN", value: ["APPROVED", "REJECTED"] }];
}

/**
 * Infers the matching Inbox tab from persisted unified query filters, if present.
 */
export function inferTabFromFilters(filters: FilterCondition[]): InboxTab | null {
  if (filters.some((f) => f.field === "submittedBy" && f.operator === "EQUALS")) {
    return "submissions";
  }
  const statusFilter = filters.find((f) => f.field === "status");
  if (!statusFilter) return null;
  if (statusFilter.operator === "EQUALS" && statusFilter.value === "RETURNED") {
    return "returned";
  }
  if (statusFilter.operator === "IN" && Array.isArray(statusFilter.value)) {
    if (statusFilter.value.includes("APPROVED") || statusFilter.value.includes("REJECTED")) {
      return "history";
    }
    if (statusFilter.value.includes("PENDING") || statusFilter.value.includes("IN_REVIEW")) {
      return "approvals";
    }
  }
  return null;
}
