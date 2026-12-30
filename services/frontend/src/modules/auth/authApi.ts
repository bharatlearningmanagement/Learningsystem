import { api } from "../../shared/api";
import type { Role } from "../../shared/roles";

export type LoginResponse = { token: string; role: Role };

export async function login(email: string, password: string, rememberMe = false): Promise<LoginResponse> {
  const res = await api.post<LoginResponse>("/auth/login", { email, password, rememberMe });
  return res.data;
}

export async function logoutOnServer(): Promise<void> {
  try {
    await api.post("/auth/logout");
  } catch {
    // Ignore: the local session is cleared either way
  }
}