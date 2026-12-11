package com.threadtrace.passport.infra.web;

import com.threadtrace.passport.application.DisplayFormatter;
import com.threadtrace.passport.application.PassportService;
import com.threadtrace.passport.application.PassportService.PassportVerification;
import com.threadtrace.passport.application.PublicPassportService;
import com.threadtrace.passport.application.PublicPassportService.Served;
import com.threadtrace.passport.application.QrService;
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
            return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.TEXT_PLAIN)
                    .body("Passport not found");
        }
        PublicPassportView view = served.view();
        String etag = "\"" + key + "-v" + view.version() + "\"";
        if (etag.equals(inm)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(CACHE).build();
        }
        Context ctx = new Context(Locale.ENGLISH);
        ctx.setVariable("view", view);
        ctx.setVariable("sections", sectionsOf(view));
        ctx.setVariable("qrUrl", "/p/" + key + "/qr.png");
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
                rows.add(new Row(label(f.getKey()), DisplayFormatter.format(f.getValue())));
            }
            out.add(new SectionModel(s.title(), rows));
        });
        return out;
    }

    /** camelCase field name to a readable label. */
    private static String label(String name) {
        String spaced = name.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }
}
