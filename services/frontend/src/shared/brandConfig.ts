export const IIMTU_NAME = "IIMT University, Meerut";
export const IIMTU_PORTAL_TITLE = "IIMT University — Examination & Academic Portal";
export const IIMTU_TAGLINE = "NAAC Accredited 'A' Grade · UGC Approved Section 2(f) & 12B";

/**
 * Ensures seeded placeholder tenant names (Apex State University, Horizon Global
 * University, EMUMS) are always presented under the official IIMT University identity.
 */
export function iimtuDisplayName(raw?: string | null): string {
  if (!raw || !raw.trim()) return IIMTU_NAME;
  const lower = raw.toLowerCase();
  if (lower.includes("apex") || lower.includes("horizon") || lower.includes("emums")) {
    return IIMTU_NAME;
  }
  return raw;
}
