import type { ApiError } from "./api";

// A Map avoids surprises from unusual keys sent by a server
const BY_CODE = new Map<string, string>([
  ["INVALID_CREDENTIALS", "Incorrect email or password."],
  ["RATE_LIMITED", "Too many attempts. Please wait a minute and try again."],
  ["VALIDATION_FAILED", "Please check the highlighted fields."],
  ["NETWORK_ERROR", "Cannot reach the server. Check your connection and try again."],
]);

export function messageFor(err: ApiError): string {
  const known = BY_CODE.get(err.code);
  if (known) return known;
  if (err.status !== null && err.status >= 500) {
    return "The service is temporarily unavailable. Please try again shortly.";
  }
  return err.message || "Something went wrong. Please try again.";
}