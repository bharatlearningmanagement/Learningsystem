import { create } from "zustand";
import { createJSONStorage, persist } from "zustand/middleware";
import { iimtuDisplayName } from "./brandConfig";

export type AssignedUniversity = {
  id: string;
  universityId: string;
  universityCode: string;
  universityName: string;
  tenantKey: string;
  status: string;
  isDefault: boolean;
  roles: { roleId: string; roleCode: string; roleName: string; scopeLevel: string }[];
};

type TenantState = {
  activeUniversityId: string | null;
  activeUniversityName: string | null;
  activeTenantKey: string | null;
  effectiveRoles: string[];
  effectivePermissions: string[];
  assignedUniversities: AssignedUniversity[];
  setAssignedUniversities: (list: AssignedUniversity[]) => void;
  setActiveContext: (ctx: {
    universityId: string | null;
    universityName: string | null;
    tenantKey: string | null;
    roles: string[];
    permissions: string[];
  }) => void;
  clearTenant: () => void;
  hasPermission: (permission: string) => boolean;
};

export const useTenantStore = create<TenantState>()(
  persist(
    (set, get) => ({
      activeUniversityId: null,
      activeUniversityName: null,
      activeTenantKey: null,
      effectiveRoles: [],
      effectivePermissions: [],
      assignedUniversities: [],
      setAssignedUniversities: (list) =>
        set({
          assignedUniversities: list.map((u) => ({
            ...u,
            universityName: iimtuDisplayName(u.universityName),
          })),
        }),
      setActiveContext: (ctx) =>
        set({
          activeUniversityId: ctx.universityId,
          activeUniversityName: iimtuDisplayName(ctx.universityName),
          activeTenantKey: ctx.tenantKey,
          effectiveRoles: ctx.roles,
          effectivePermissions: ctx.permissions,
        }),
      clearTenant: () =>
        set({
          activeUniversityId: null,
          activeUniversityName: null,
          activeTenantKey: null,
          effectiveRoles: [],
          effectivePermissions: [],
          assignedUniversities: [],
        }),
      hasPermission: (permission) => get().effectivePermissions.includes(permission),
    }),
    {
      name: "exam-tenant",
      storage: createJSONStorage(() => sessionStorage),
    }
  )
);
