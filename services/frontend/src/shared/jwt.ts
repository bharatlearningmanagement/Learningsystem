import { isRole, type Role } from "./roles";

export type TokenClaims = {
  sub: string;
  role: Role;
  exp: number;
  organisationId?: string;
};

// For display and expiry checks only. The browser cannot verify the signature.
// The real check always happens in the gateway and the services.
export function decodeToken(token: string): TokenClaims | null {
  try {
    const payload = token.split(".")[1];
    const binary = atob(payload.replace(/-/g, "+").replace(/_/g, "/"));
    const json = decodeURIComponent(
      Array.from(binary, (c) => "%" + c.charCodeAt(0).toString(16).padStart(2, "0")).join("")
    );
    const c = JSON.parse(json);
    if (typeof c.sub !== "string" || typeof c.exp !== "number" || !isRole(c.role)) return null;
    return {
      sub: c.sub,
      role: c.role,
      exp: c.exp,
      ...(typeof c.organisation_id === "string" ? { organisationId: c.organisation_id } : {}),
    };
  } catch {
    return null;
  }
}