import { useEffect, useState } from "react";
import { api } from "./api";
import { useTenantStore } from "./tenantStore";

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

type UniversitySummary = {
  id: string;
  code: string;
  name: string;
  shortName: string | null;
  timezone: string;
  accreditationBody: string | null;
  accreditationGrade: string | null;
};

export function useActiveUniversityBranding(): ActiveUniversityBranding | null {
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const [branding, setBranding] = useState<ActiveUniversityBranding | null>(null);

  useEffect(() => {
    let active = true;

    const applyTitle = (data: ActiveUniversityBranding) => {
      if (data.branding?.displayTitle || data.name) {
        document.title = data.branding.displayTitle || data.name;
      }
    };

    if (activeUniversityId) {
      Promise.all([
        api.get<UniversitySummary>(`/v1/academic/universities/${activeUniversityId}`),
        api.get<ActiveUniversityBranding["branding"]>(`/v1/academic/universities/${activeUniversityId}/branding`),
      ])
        .then(([uniRes, brandRes]) => {
          if (!active) return;
          const combined: ActiveUniversityBranding = {
            universityId: uniRes.data.id,
            code: uniRes.data.code,
            name: uniRes.data.name,
            shortName: uniRes.data.shortName,
            timezone: uniRes.data.timezone,
            accreditationBody: uniRes.data.accreditationBody,
            accreditationGrade: uniRes.data.accreditationGrade,
            branding: brandRes.data,
          };
          setBranding(combined);
          applyTitle(combined);
        })
        .catch(() => {
          // Fall back gracefully if university branding cannot be loaded
        });
    } else {
      api
        .get<ActiveUniversityBranding>("/v1/academic/universities/active-branding", {
          validateStatus: (status) => status === 200 || status === 204,
        })
        .then((res) => {
          if (!active) return;
          if (res.status === 200 && res.data && res.data.branding) {
            setBranding(res.data);
            applyTitle(res.data);
          }
        })
        .catch(() => {
          // Gracefully fall back to default portal branding if unavailable
        });
    }

    return () => {
      active = false;
    };
  }, [activeUniversityId]);

  return branding;
}
