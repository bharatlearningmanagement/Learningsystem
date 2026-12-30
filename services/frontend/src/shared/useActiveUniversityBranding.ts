import { useEffect, useState } from "react";
import { api } from "./api";
import { useTenantStore } from "./tenantStore";
import { IIMTU_NAME, IIMTU_PORTAL_TITLE, IIMTU_TAGLINE } from "./brandConfig";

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

    const normalize = (data: ActiveUniversityBranding): ActiveUniversityBranding => ({
      ...data,
      name: IIMTU_NAME,
      shortName: "IIMTU",
      accreditationBody: data.accreditationBody || "NAAC",
      accreditationGrade: data.accreditationGrade || "A",
      branding: {
        ...data.branding,
        displayTitle: IIMTU_NAME,
        tagline: IIMTU_TAGLINE,
      },
    });

    document.title = IIMTU_PORTAL_TITLE;

    if (activeUniversityId) {
      Promise.all([
        api.get<UniversitySummary>(`/v1/academic/universities/${activeUniversityId}`),
        api.get<ActiveUniversityBranding["branding"]>(`/v1/academic/universities/${activeUniversityId}/branding`),
      ])
        .then(([uniRes, brandRes]) => {
          if (!active) return;
          const combined = normalize({
            universityId: uniRes.data.id,
            code: uniRes.data.code,
            name: uniRes.data.name,
            shortName: uniRes.data.shortName,
            timezone: uniRes.data.timezone,
            accreditationBody: uniRes.data.accreditationBody,
            accreditationGrade: uniRes.data.accreditationGrade,
            branding: brandRes.data,
          });
          setBranding(combined);
          document.title = IIMTU_PORTAL_TITLE;
        })
        .catch(() => {
          // Keep IIMT University defaults
        });
    } else {
      api
        .get<ActiveUniversityBranding>("/v1/academic/universities/active-branding", {
          validateStatus: (status) => status === 200 || status === 204,
        })
        .then((res) => {
          if (!active) return;
          if (res.status === 200 && res.data && res.data.branding) {
            setBranding(normalize(res.data));
            document.title = IIMTU_PORTAL_TITLE;
          }
        })
        .catch(() => {
          // Keep IIMT University defaults
        });
    }

    return () => {
      active = false;
    };
  }, [activeUniversityId]);

  return branding;
}
