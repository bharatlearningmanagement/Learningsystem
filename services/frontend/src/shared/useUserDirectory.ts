import { useCallback, useEffect, useState } from "react";
import { api } from "./api";
import { roleDisplayLabel } from "./roles";

export type DirectoryUser = {
  id: string;
  fullName?: string | null;
  name?: string | null;
  email?: string | null;
  role?: string | null;
};

export type ResolvedActor = {
  id: string;
  name: string;
  email: string;
  role: string;
  roleLabel: string;
  found: boolean;
};

let cachedUsers: DirectoryUser[] | null = null;
let inflight: Promise<DirectoryUser[]> | null = null;

async function fetchUsers(): Promise<DirectoryUser[]> {
  if (cachedUsers) return cachedUsers;
  if (!inflight) {
    inflight = api
      .get<DirectoryUser[]>("/auth/admin/users")
      .then((res) => {
        const list = Array.isArray(res.data) ? res.data : [];
        cachedUsers = list;
        return list;
      })
      .catch(() => [] as DirectoryUser[])
      .finally(() => {
        inflight = null;
      });
  }
  return inflight;
}

export function clearUserDirectoryCache(): void {
  cachedUsers = null;
}

/**
 * Resolves user UUIDs (createdBy, submittedBy, approvedBy, performedBy) into
 * human-readable Full Name, Email, and Role using /auth/admin/users.
 * Cached in memory for the session; safely degrades to short UUID if unavailable.
 */
export function useUserDirectory() {
  const [users, setUsers] = useState<DirectoryUser[]>(cachedUsers ?? []);

  useEffect(() => {
    let active = true;
    void fetchUsers().then((list) => {
      if (active) setUsers(list);
    });
    return () => {
      active = false;
    };
  }, []);

  const resolveActor = useCallback(
    (userId: string | null | undefined, fallbackRole?: string | null): ResolvedActor | null => {
      if (!userId) return null;
      const match = users.find((u) => u.id === userId);
      const role = match?.role ?? fallbackRole ?? "";
      if (match) {
        const name = (match.fullName || match.name || match.email || userId.slice(0, 8)).trim();
        return {
          id: userId,
          name,
          email: match.email ?? "",
          role,
          roleLabel: role ? roleDisplayLabel(role) : "—",
          found: true,
        };
      }
      return {
        id: userId,
        name: `User ${userId.slice(0, 8)}`,
        email: "",
        role,
        roleLabel: role ? roleDisplayLabel(role) : "—",
        found: false,
      };
    },
    [users],
  );

  return { users, resolveActor };
}
