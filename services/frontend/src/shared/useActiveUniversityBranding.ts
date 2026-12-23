import { useEffect, useState } from "react";
import { api } from "./api";

export type ActiveUniversityBranding = {
  universityId: string;
  code: string;
  name: string;
  shortName: string | null;
  timezone: string;
  accreditationBody: string | null;
  accreditationGrade: string | null;
  branding: {
    displayTitle: string | null;
    tagline: string | null;
    logoUrl: string | null;
    bannerUrl: string | null;
    emblemUrl: string | null;
    faviconUrl: string | null;
    primaryColor: string;
    secondaryColor: string;
    accentColor: string;
    documentHeaderText: string | null;
    documentFooterText: string | null;
  };
};

export function useActiveUniversityBranding(): ActiveUniversityBranding | null {
  const [branding, setBranding] = useState<ActiveUniversityBranding | null>(null);

  useEffect(() => {
    let active = true;
    api
      .get<ActiveUniversityBranding>("/v1/academic/universities/active-branding", {
        validateStatus: (status) => status === 200 || status === 204,
      })
      .then((res) => {
        if (!active) return;
        if (res.status === 200 && res.data && res.data.branding) {
          setBranding(res.data);
          if (res.data.branding.displayTitle || res.data.name) {
            document.title = res.data.branding.displayTitle || res.data.name;
          }
        }
      })
      .catch(() => {
        // Gracefully fall back to default portal branding if unavailable
      });
    return () => {
      active = false;
    };
  }, []);

  return branding;
}
