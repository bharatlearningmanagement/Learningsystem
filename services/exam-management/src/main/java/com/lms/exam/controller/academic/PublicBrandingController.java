package com.lms.exam.controller.academic;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.*;

/**
 * Unauthenticated pre-login branding endpoint.
 * Resolves a university strictly from hostname/subdomain/custom_domain (or optional local tenant code).
 * Returns ONLY public display fields — never exposes internal IDs or enumerates unknown universities.
 */
@RestController
@RequestMapping("/api/v1/public/branding")
public class PublicBrandingController {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final JdbcTemplate jdbc;

    public PublicBrandingController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record PolicyLink(String label, String url) {}

    public record PublicBrandingResponse(
            boolean matched,
            String universityName,
            String pageTitle,
            String loginTitle,
            String loginHeading,
            String loginSubheading,
            String bannerUrl,
            String logoUrl,
            String faviconUrl,
            String primaryColor,
            String secondaryColor,
            String accentColor,
            String footerText,
            List<PolicyLink> policyLinks,
            String vendorName,
            String vendorLogoUrl
    ) {
        static PublicBrandingResponse neutralFallback() {
            return new PublicBrandingResponse(
                    false,
                    "EMUMS",
                    "Sign in — EMUMS Portal",
                    "Examination Management",
                    "Welcome back",
                    "Sign in to access your examination workspace.",
                    null,
                    null,
                    null,
                    "#4A235A",
                    "#0F766E",
                    "#5E2E73",
                    "© EMUMS Multi-Tenant University Platform",
                    List.of(),
                    null,
                    null
            );
        }
    }

    @GetMapping
    public ResponseEntity<PublicBrandingResponse> getPublicBranding(
            @RequestParam(required = false) String host,
            @RequestParam(required = false) String tenant,
            @RequestHeader(value = "Host", required = false) String hostHeader) {

        String candidateHost = normalizeHost(host != null && !host.isBlank() ? host : hostHeader);
        String tenantCode = (tenant != null && !tenant.isBlank()) ? tenant.trim().toLowerCase(Locale.ROOT) : null;
        String subdomain = extractSubdomain(candidateHost);

        List<Map<String, Object>> rows = List.of();
        if (candidateHost != null && !isLocalHost(candidateHost)) {
            rows = queryByDomainOrCode(candidateHost, subdomain);
        } else if (tenantCode != null) {
            rows = queryByDomainOrCode(tenantCode, tenantCode);
        }

        PublicBrandingResponse payload = rows.isEmpty()
                ? PublicBrandingResponse.neutralFallback()
                : mapRow(rows.get(0));

        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic())
                .body(payload);
    }

    private List<Map<String, Object>> queryByDomainOrCode(String domain, String code) {
        try {
            return jdbc.queryForList("""
                    SELECT u.name,
                           b.display_title, b.tagline,
                           b.login_heading, b.login_subheading,
                           b.banner_url, b.logo_url, b.favicon_url,
                           b.primary_color, b.secondary_color, b.accent_color,
                           b.document_footer_text, b.policy_links_json,
                           b.vendor_name, b.vendor_logo_url
                    FROM exam_management.universities u
                    LEFT JOIN exam_management.university_branding b
                      ON b.university_id = u.id
                    WHERE UPPER(u.status) = 'ACTIVE'
                      AND (
                        (u.custom_domain IS NOT NULL AND LOWER(u.custom_domain) = ?)
                        OR LOWER(u.code) = ?
                      )
                    LIMIT 1
                    """, domain, code != null ? code : domain);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private PublicBrandingResponse mapRow(Map<String, Object> r) {
        String uniName = str(r.get("name"), "EMUMS");
        String displayTitle = str(r.get("display_title"), uniName);
        String title = str(r.get("display_title"), "Examination Management");
        String heading = str(r.get("login_heading"), "Welcome back");
        String subheading = str(r.get("login_subheading"), str(r.get("tagline"), "Sign in to access your examination workspace."));
        String rawFooter = strOrNull(r.get("document_footer_text"));
        String footer = (rawFooter != null && !rawFooter.toLowerCase(Locale.ROOT).contains("computer generated"))
                ? rawFooter
                : "© " + java.time.Year.now().getValue() + " " + uniName + ". All rights reserved.";
        return new PublicBrandingResponse(
                true,
                uniName,
                displayTitle + " — Sign in",
                title,
                heading,
                subheading,
                safeUrl(r.get("banner_url")),
                safeUrl(r.get("logo_url")),
                safeUrl(r.get("favicon_url")),
                safeColor(r.get("primary_color"), "#4A235A"),
                safeColor(r.get("secondary_color"), "#0F766E"),
                safeColor(r.get("accent_color"), "#5E2E73"),
                footer,
                parsePolicyLinks(r.get("policy_links_json")),
                strOrNull(r.get("vendor_name")),
                safeUrl(r.get("vendor_logo_url"))
        );
    }

    private List<PolicyLink> parsePolicyLinks(Object raw) {
        if (raw == null) return List.of();
        try {
            List<Map<String, String>> list = MAPPER.readValue(String.valueOf(raw), new TypeReference<>() {});
            List<PolicyLink> out = new ArrayList<>();
            for (Map<String, String> item : list) {
                String label = item.get("label");
                String url = safeHttpsOnly(item.get("url"));
                if (label != null && !label.isBlank() && url != null) {
                    out.add(new PolicyLink(label.trim(), url));
                }
            }
            return out;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static String safeUrl(Object val) {
        String s = strOrNull(val);
        if (s == null) return null;
        if (s.startsWith("https://") || s.startsWith("/")) return s;
        return null;
    }

    private static String safeHttpsOnly(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.startsWith("https://") ? t : null;
    }

    private static String safeColor(Object val, String fallback) {
        String s = strOrNull(val);
        return (s != null && s.matches("^#[0-9A-Fa-f]{6}$")) ? s : fallback;
    }

    private static String str(Object val, String fallback) {
        String s = strOrNull(val);
        return s != null ? s : fallback;
    }

    private static String strOrNull(Object val) {
        if (val == null) return null;
        String s = String.valueOf(val).trim();
        return s.isEmpty() ? null : s;
    }

    private static String normalizeHost(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String h = raw.trim().toLowerCase(Locale.ROOT);
        int colon = h.indexOf(':');
        return colon > 0 ? h.substring(0, colon) : h;
    }

    private static boolean isLocalHost(String host) {
        return "localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host);
    }

    private static String extractSubdomain(String host) {
        if (host == null) return null;
        int dot = host.indexOf('.');
        return dot > 0 ? host.substring(0, dot) : null;
    }
}
