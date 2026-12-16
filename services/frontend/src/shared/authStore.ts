import { create } from "zustand";
import { createJSONStorage, persist } from "zustand/middleware";
import { decodeToken } from "./jwt";
import type { Role } from "./roles";

type AuthState = {
  token: string | null;
  userId: string | null;
  role: Role | null;
  expiresAt: number | null;            // epoch seconds
  setSession: (token: string) => boolean;
  logout: () => void;
};

export const useAuthStore = create<AuthState>()(
  persist(
    (set) => ({
      token: null,
      userId: null,
      role: null,
      expiresAt: null,
      setSession: (token) => {
        const claims = decodeToken(token);
        if (!claims) return false;
        set({ token, userId: claims.sub, role: claims.role, expiresAt: claims.exp });
        return true;
      },
      logout: () => set({ token: null, userId: null, role: null, expiresAt: null }),
    }),
    {
      name: "exam-auth",
      storage: createJSONStorage(() => sessionStorage),
      partialize: (s) => ({
        token: s.token, userId: s.userId, role: s.role, expiresAt: s.expiresAt,
      }),
    }
  )
);

export const useIsAuthenticated = () =>
  useAuthStore((s) => !!s.token && !!s.expiresAt && s.expiresAt * 1000 > Date.now());