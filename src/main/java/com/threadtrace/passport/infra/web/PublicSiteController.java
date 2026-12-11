package com.threadtrace.passport.infra.web;

import com.threadtrace.passport.application.PassportService;
import com.threadtrace.passport.application.PassportService.PassportVerification;
import com.threadtrace.passport.application.PublicPassportService;
import com.threadtrace.passport.domain.PassportSummary;
import com.threadtrace.shared.NotFoundException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.ModelAndView;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The public website around the passports: catalogue, brand pages, verification page and an about page. Built only
 * from public passport views. The pages refresh themselves by polling {@code /api/public/passports} (live.js).
 */
@Controller
public class PublicSiteController {
    public record BrandLink(String name, String slug, long passports) {
    }

    public record Stats(int passports, int brands, String avgRecycled, int certified) {
    }

    private final PublicPassportService service;
    private final PassportService passports;

    public PublicSiteController(PublicPassportService service, PassportService passports) {
        this.service = service;
        this.passports = passports;
    }

    @GetMapping("/")
    public String home(Model model) {
        List<PassportSummary> all = service.catalogue();
        model.addAttribute("passports", all);
        model.addAttribute("brands", brands(all));
        model.addAttribute("stats", stats(all));
        model.addAttribute("active", "home");
        return "home";
    }

    @GetMapping("/brands/{slug}")
    public String brand(@PathVariable String slug, Model model) {
        List<PassportSummary> all = service.catalogue();
        List<PassportSummary> mine = all.stream().filter(p -> slug.equals(p.brandSlug())).toList();
        if (mine.isEmpty()) {
            throw new NotFoundException("Brand " + slug + " not found");
        }
        model.addAttribute("brandName", mine.get(0).brand());
        model.addAttribute("brandSlug", slug);
        model.addAttribute("passports", mine);
        model.addAttribute("brands", brands(all));
        model.addAttribute("stats", stats(mine));
        model.addAttribute("active", "brands");
        return "brand";
    }

    @GetMapping("/about")
    public String about(Model model) {
        model.addAttribute("brands", brands(service.catalogue()));
        model.addAttribute("active", "about");
        return "about";
    }

    /** FR10 for people: the verification result as a page, next to the JSON at /api/public/verify/{key}. */
    @GetMapping("/p/{key}/verify")
    public String verify(@PathVariable String key, @RequestParam(required = false) Integer v, Model model) {
        PassportVerification result = passports.verify(key, v);
        model.addAttribute("key", key);
        model.addAttribute("result", result);
        model.addAttribute("brands", brands(service.catalogue()));
        model.addAttribute("active", "home");
        return "verify";
    }

    /**
     * The catalogue as JSON. Its ETag changes whenever a passport is added or gets a new version, which is what the
     * pages poll for. Never cached without revalidation.
     */
    @GetMapping("/api/public/passports")
    @ResponseBody
    public ResponseEntity<List<PassportSummary>> catalogue(
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String inm) {
        List<PassportSummary> all = service.catalogue();
        String signature = all.stream().map(p -> p.key() + ":" + p.version()).sorted()
                .collect(Collectors.joining(","));
        String etag = "\"" + UUID.nameUUIDFromBytes(signature.getBytes(StandardCharsets.UTF_8)) + "\"";
        if (etag.equals(inm)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(CacheControl.noCache())
                    .build();
        }
        return ResponseEntity.ok().eTag(etag).cacheControl(CacheControl.noCache()).body(all);
    }

    /** A missing passport or brand gets a page of the site, not the JSON error the API answers with. */
    @ExceptionHandler(NotFoundException.class)
    public ModelAndView notFound() {
        ModelAndView mv = new ModelAndView("notfound", HttpStatus.NOT_FOUND);
        mv.addObject("brands", brands(service.catalogue()));
        mv.addObject("active", "");
        return mv;
    }

    static List<BrandLink> brands(List<PassportSummary> all) {
        Map<String, List<PassportSummary>> bySlug = all.stream().filter(p -> p.brand() != null)
                .collect(Collectors.groupingBy(PassportSummary::brandSlug, LinkedHashMap::new, Collectors.toList()));
        return bySlug.values().stream().map(l -> new BrandLink(l.get(0).brand(), l.get(0).brandSlug(), l.size()))
                .sorted(Comparator.comparing(BrandLink::name)).toList();
    }

    static Stats stats(List<PassportSummary> all) {
        OptionalDouble avg = all.stream().filter(p -> p.recycledPct() != null)
                .mapToDouble(PassportSummary::recycledPct).average();
        int brands = all.stream().map(PassportSummary::brandSlug).collect(Collectors.toCollection(TreeSet::new)).size();
        int certified = (int) all.stream().filter(p -> p.certificates() > 0).count();
        return new Stats(all.size(), brands, avg.isPresent() ? String.format("%.0f%%", avg.getAsDouble()) : "–",
                certified);
    }
}
