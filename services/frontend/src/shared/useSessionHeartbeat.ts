import { useEffect } from "react";
import { api } from "./api";

export function useSessionHeartbeat(enabled: boolean) {
  useEffect(() => {
    if (!enabled) return;

    const beat = () => {
      api.post("/auth/heartbeat").catch(() => {});   // a 401 is handled by the interceptor
    };
    beat();
    const id = window.setInterval(beat, 30_000);
    const onVisible = () => { if (!document.hidden) beat(); };
    document.addEventListener("visibilitychange", onVisible);

    return () => {
      window.clearInterval(id);
      document.removeEventListener("visibilitychange", onVisible);
    };
  }, [enabled]);
}