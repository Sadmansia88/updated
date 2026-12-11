package com.threadtrace.passport.infra.web;

import com.threadtrace.passport.application.DisplayFormatter;
import com.threadtrace.passport.application.PassportService;
import com.threadtrace.passport.application.PassportService.PassportVerification;
import com.threadtrace.passport.application.PublicPassportService;
import com.threadtrace.passport.application.PublicPassportService.Served;
import com.threadtrace.passport.application.QrService;
import com.threadtrace.passport.domain.PassportSummary;
import com.threadtrace.passport.domain.PublicPassportView;
import com.threadtrace.shared.NotFoundException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * FR7 / FR8 / QA4: the public side. No authentication, no database access of its own, only the public view.
 * HTTP caching: strong ETag per passport version, Cache-Control with stale-if-error, small self-contained page.
 */
@Controller
public class PublicPassportController {
    public record Row(String label, String text) {
    }

    public record SectionModel(String title, List<Row> rows) {
    }

    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic()
            .staleIfError(Duration.ofDays(1));

    private final PublicPassportService service;
    private final PassportService passports;
    private final QrService qr;
    private final SpringTemplateEngine templates;

    public PublicPassportController(PublicPassportService service, PassportService passports, QrService qr,
                                    SpringTemplateEngine templates) {
        this.service = service;
        this.passports = passports;
        this.qr = qr;
        this.templates = templates;
    }

    /** The page the QR code opens. */
    @GetMapping(value = "/p/{key}", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public ResponseEntity<String> page(@PathVariable String key, @RequestParam(required = false) Integer v,
                                       @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String inm) {
        Served served;
        try {
            served = service.get(key, v);
        } catch (NotFoundException e) {
            Context ctx = new Context(Locale.ENGLISH);
            List<PassportSummary> all = service.catalogue();
            ctx.setVariable("brands", PublicSiteController.brands(all));
            ctx.setVariable("active", "");
            return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.TEXT_HTML)
                    .body(templates.process("notfound", ctx));
        }
        PublicPassportView view = served.view();
        List<PassportSummary> all = service.catalogue();
        List<Integer> versions = service.versions(key);
        int latest = versions.isEmpty() ? view.version() : versions.get(versions.size() - 1);
        // the page also lists the versions, so its tag changes when a newer version is published
        String etag = "\"" + key + "-v" + view.version() + "-of-" + latest + "\"";
        if (etag.equals(inm)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(CACHE).build();
        }
        Context ctx = new Context(Locale.ENGLISH);
        ctx.setVariable("view", view);
        ctx.setVariable("sections", sectionsOf(view));
        ctx.setVariable("qrUrl", "/p/" + key + "/qr.png");
        ctx.setVariable("versions", versions);
        ctx.setVariable("latest", latest);
        ctx.setVariable("viewingLatest", view.version() == latest);
        ctx.setVariable("summary", PassportSummary.of(view));
        ctx.setVariable("related", all.stream().filter(p -> !p.key().equals(key)).limit(3).toList());
        ctx.setVariable("brands", PublicSiteController.brands(all));
        ctx.setVariable("active", "home");
        ctx.setVariable("fromCache", served.fromCache());
        String html = templates.process("passport", ctx);
        return ResponseEntity.ok().eTag(etag).cacheControl(CACHE)
                .header("X-Served-From", served.fromCache() ? "cache" : "database")
                .contentType(MediaType.TEXT_HTML).body(html);
    }

    @GetMapping("/p/{key}/qr.png")
    @ResponseBody
    public ResponseEntity<byte[]> qrCode(@PathVariable String key) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                .contentType(MediaType.IMAGE_PNG).body(qr.png(key, 240));
    }

    /** The same public passport as JSON (what a machine reads behind the QR code). */
    @GetMapping(value = "/api/public/passports/{key}", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<PublicPassportView> json(@PathVariable String key,
                                                   @RequestParam(required = false) Integer version,
                                                   @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String inm) {
        Served served;
        try {
            served = service.get(key, version);
        } catch (NotFoundException e) {
            return ResponseEntity.notFound().build();
        }
        String etag = "\"" + key + "-v" + served.view().version() + "\"";
        if (etag.equals(inm)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(CACHE).build();
        }
        return ResponseEntity.ok().eTag(etag).cacheControl(CACHE)
                .header("X-Served-From", served.fromCache() ? "cache" : "database").body(served.view());
    }

    /** FR10: proof that the events behind the passport have not been altered. Reveals no lot identifiers. */
    @GetMapping(value = "/api/public/verify/{key}", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<PassportVerification> verify(@PathVariable String key,
                                                       @RequestParam(required = false) Integer version) {
        try {
            return ResponseEntity.ok(passports.verify(key, version));
        } catch (NotFoundException e) {
            return ResponseEntity.notFound().build();
        }
    }

    private static List<SectionModel> sectionsOf(PublicPassportView view) {
        List<SectionModel> out = new ArrayList<>();
        view.sections().forEach(s -> {
            List<Row> rows = new ArrayList<>();
            for (Map.Entry<String, Object> f : new LinkedHashMap<>(s.fields()).entrySet()) {
                if (f.getValue() != null) {
                    rows.add(new Row(label(f.getKey()), text(f.getKey(), f.getValue())));
                }
            }
            if (!rows.isEmpty()) {
                out.add(new SectionModel(s.title(), rows));
            }
        });
        return out;
    }

    /** Labels for the fields people read most; any other field name is turned from camelCase into words. */
    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("styleCode", "Style code"), Map.entry("destinationCountry", "Sold in"),
            Map.entry("fibresPct", "Fibres"), Map.entry("recycledContentPct", "Recycled content"),
            Map.entry("organicContentPct", "Organic content"), Map.entry("countryByStep", "Made in"),
            Map.entry("certificates", "Valid certificates"), Map.entry("endOfLife", "End of life"),
            Map.entry("waterLitres", "Water"), Map.entry("energyKwh", "Energy"), Map.entry("co2eKg", "CO₂e emissions"),
            Map.entry("declaredRecycledPct", "Recycled content declared"),
            Map.entry("declaredOrganicPct", "Organic content declared"),
            Map.entry("facilities", "Facilities"), Map.entry("purchasePrices", "Purchase prices"),
            Map.entry("facilityConfidential", "Exact addresses and workers"),
            Map.entry("evidenceFiles", "Certificate files"), Map.entry("integrityRoot", "Integrity fingerprint"),
            Map.entry("lotCount", "Lots behind this passport"), Map.entry("lots", "Lot codes"));

    /** camelCase field name to a readable label. */
    public static String label(String name) {
        String known = LABELS.get(name);
        if (known != null) {
            return known;
        }
        String spaced = name.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    /** A field value as text, with its unit, and certificates and per-step origins written out. */
    @SuppressWarnings("unchecked")
    public static String text(String name, Object value) {
        String unit = name.endsWith("Pct") ? "%" : name.endsWith("Litres") ? " L per piece"
                : name.endsWith("Kwh") ? " kWh per piece" : name.endsWith("Kg") ? " kg per piece" : "";
        if (value instanceof Number && !unit.isEmpty()) {
            return DisplayFormatter.format(value) + unit;
        }
        if ("fibresPct".equals(name) && value instanceof Map<?, ?> m) {
            List<String> parts = new ArrayList<>();
            m.forEach((k, v) -> parts.add(DisplayFormatter.format(v) + "% " + k));
            return String.join(", ", parts);
        }
        if ("countryByStep".equals(name) && value instanceof Map<?, ?> m) {
            List<String> parts = new ArrayList<>();
            m.forEach((k, v) -> parts.add(k + " in " + DisplayFormatter.format(v).replace("; ", " and ")));
            return String.join(" · ", parts);
        }
        if ("facilities".equals(name) && value instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Map<?, ?> f) {
                    parts.add(f.get("step") + ": " + f.get("name") + " (" + f.get("city") + ", " + f.get("country") + ")");
                }
            }
            return String.join("\n", parts);
        }
        if ("purchasePrices".equals(name) && value instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Map<?, ?> p) {
                    parts.add(p.get("lot") + " from " + p.get("supplier") + ": unit price " + p.get("unitPrice"));
                }
            }
            return String.join("\n", parts);
        }
        if ("facilityConfidential".equals(name) && value instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Map<?, ?> f) {
                    parts.add(f.get("name") + ": " + f.get("addressExact")
                            + (f.get("workerCount") == null ? "" : ", " + f.get("workerCount") + " workers"));
                }
            }
            return String.join("\n", parts);
        }
        if ("findings".equals(name) && value instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            list.forEach(o -> parts.add(DisplayFormatter.format(o)));
            return String.join("\n", parts);
        }
        if ("evidenceFiles".equals(name) && value instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Map<?, ?> f) {
                    parts.add(String.valueOf(f.get("type")).toUpperCase(Locale.ROOT) + " certificate file " + f.get("file"));
                }
            }
            return String.join("\n", parts);
        }
        if ("certificates".equals(name) && value instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Map<?, ?> c) {
                    parts.add(c.get("standard") + ", issued by " + c.get("issuer") + ", valid until " + c.get("validUntil"));
                } else {
                    parts.add(DisplayFormatter.format(o));
                }
            }
            return String.join("; ", parts);
        }
        return DisplayFormatter.format(value);
    }
}
