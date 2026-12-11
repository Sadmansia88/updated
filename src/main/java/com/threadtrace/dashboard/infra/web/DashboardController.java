package com.threadtrace.dashboard.infra.web;

import com.threadtrace.audit.application.Finding;
import com.threadtrace.audit.application.ProblemScanner;
import com.threadtrace.config.TtProperties;
import com.threadtrace.evidence.application.EvidenceService;
import com.threadtrace.evidence.domain.Alert;
import com.threadtrace.evidence.domain.Evidence;
import com.threadtrace.footprint.application.FootprintService;
import com.threadtrace.footprint.domain.Footprint;
import com.threadtrace.integrity.application.IntegrityService;
import com.threadtrace.lot.application.TraceService;
import com.threadtrace.lot.application.TraceService.LotView;
import com.threadtrace.lot.application.TraceService.TraceResult;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.passport.application.AudienceRestrictedPassportAccess;
import com.threadtrace.passport.application.PublicPassportService;
import com.threadtrace.passport.domain.PassportSummary;
import com.threadtrace.passport.domain.PassportView;
import com.threadtrace.passport.domain.SectionView;
import com.threadtrace.passport.infra.web.PublicPassportController;
import com.threadtrace.security.CallerResolver;
import com.threadtrace.shared.Audience;
import com.threadtrace.shared.Caller;
import com.threadtrace.shared.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The partner dashboard (browser, signed in): factory, brand and auditor each see what their role allows.
 * It only reads, and it goes through the same application services as the API, so a brand is scoped to its own
 * lots and passports here exactly as in the API (FR3, FR5, FR8).
 */
@Controller
@RequestMapping("/app")
public class DashboardController {

    /** Who is signed in, for the layout. */
    public record Me(String username, String role, String brandCode, boolean factory, boolean brand, boolean auditor) {
    }

    public record Row(String label, String text, boolean confidential) {
    }

    public record Section(String title, List<Row> rows) {
    }

    public record PassportLink(String key, String style, String brand, int version) {
    }

    public record AlertRow(String kind, String message, String raised) {
    }

    /** One column of the lineage picture: the lots at the same distance from the traced lot. */
    public record Level(int depth, String title, List<TraceService.TraceNode> nodes) {
    }

    private final TraceService trace;
    private final ProblemScanner scanner;
    private final EvidenceService evidence;
    private final IntegrityService integrity;
    private final FootprintService footprint;
    private final PublicPassportService publicPassports;
    private final AudienceRestrictedPassportAccess passports;
    private final CallerResolver callers;
    private final TtProperties props;
    private final Clock clock;

    public DashboardController(TraceService trace, ProblemScanner scanner, EvidenceService evidence,
                               IntegrityService integrity, FootprintService footprint,
                               PublicPassportService publicPassports, AudienceRestrictedPassportAccess passports,
                               CallerResolver callers, TtProperties props, Clock clock) {
        this.trace = trace;
        this.scanner = scanner;
        this.evidence = evidence;
        this.integrity = integrity;
        this.footprint = footprint;
        this.publicPassports = publicPassports;
        this.passports = passports;
        this.callers = callers;
        this.props = props;
        this.clock = clock;
    }

    @ModelAttribute("me")
    public Me me(Authentication auth) {
        Caller c = callers.resolve(auth);
        boolean auditor = c.audience() == Audience.AUDITOR;
        boolean brand = c.audience() == Audience.BRAND && !c.factory();
        String role = auditor ? "Auditor" : c.factory() ? "Factory" : brand ? "Brand" : "Visitor";
        return new Me(c.username(), role, c.brandCode(), c.factory(), brand, auditor);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    // ------------------------------------------------------------------ overview

    @GetMapping
    public String home(Authentication auth, Model model) {
        Caller caller = callers.resolve(auth);
        Me me = me(auth);
        List<LotView> lots = trace.visibleLots(caller);
        model.addAttribute("lotCount", lots.size());
        model.addAttribute("recentLots", lots.stream()
                .sorted(Comparator.comparing(LotView::code).reversed()).limit(8).toList());
        model.addAttribute("cartons", lots.stream().filter(l -> "CARTON".equals(l.unit())).limit(6).toList());
        if (me.factory() || me.auditor()) {
            List<Evidence> expiring = evidence.expiringWithin(props.expiryAlertDays());
            model.addAttribute("expiring", expiring);
            model.addAttribute("alerts", evidence.alerts());
        }
        if (me.auditor()) {
            List<Finding> findings = scanner.scanAll(today());
            model.addAttribute("findings", findings);
        }
        if (me.brand() || me.auditor()) {
            model.addAttribute("passports", visiblePassports(caller));
        }
        model.addAttribute("page", "home");
        return "app/home";
    }

    // ------------------------------------------------------------------ lots (FR2)

    @GetMapping("/lots")
    public String lots(Authentication auth, Model model) {
        model.addAttribute("lots", trace.visibleLots(callers.resolve(auth)));
        model.addAttribute("page", "lots");
        return "app/lots";
    }

    @GetMapping("/lots/{code}")
    public String lot(@PathVariable String code, Authentication auth, Model model) {
        Caller caller = callers.resolve(auth);
        Me me = me(auth);
        LotView view = trace.lot(code, caller); // 404 for another brand's lot
        Lot lot = trace.scopedLot(code, caller);
        Footprint total = footprint.ofLot(lot);
        model.addAttribute("lot", view);
        model.addAttribute("events", trace.history(code, caller));
        model.addAttribute("footprint", total);
        model.addAttribute("perPiece", footprint.perPiece(lot, total));
        model.addAttribute("method", footprint.method());
        if (me.factory() || me.auditor()) {
            model.addAttribute("integrity", integrity.verifyLot(code));
        }
        model.addAttribute("page", "lots");
        return "app/lot";
    }

    // ------------------------------------------------------------------ trace (FR3)

    @GetMapping("/trace")
    public String trace(@RequestParam(required = false) String code,
                        @RequestParam(defaultValue = "backward") String dir,
                        @RequestParam(required = false) String style,
                        Authentication auth, Model model) {
        Caller caller = callers.resolve(auth);
        model.addAttribute("page", "trace");
        model.addAttribute("code", code == null ? "" : code.trim());
        model.addAttribute("dir", "forward".equals(dir) ? "forward" : "backward");
        model.addAttribute("style", style == null ? "" : style.trim());
        model.addAttribute("examples", trace.visibleLots(caller).stream()
                .filter(l -> "CARTON".equals(l.unit()) || "receive".equalsIgnoreCase(l.originStep()))
                .limit(8).toList());
        TraceResult result = null;
        String error = null;
        try {
            if (style != null && !style.isBlank()) {
                result = trace.backwardStyle(style.trim(), caller);
            } else if (code != null && !code.isBlank()) {
                result = "forward".equals(dir) ? trace.forward(code.trim(), caller) : trace.backward(code.trim(), caller);
            }
        } catch (NotFoundException e) {
            error = "Nothing found for that code, or it belongs to a brand you cannot see.";
        }
        model.addAttribute("result", result);
        model.addAttribute("levels", result == null ? List.of() : levels(result));
        model.addAttribute("error", error);
        return "app/trace";
    }

    // ------------------------------------------------------------------ evidence alerts (FR5)

    @GetMapping("/alerts")
    public String alerts(Model model) {
        model.addAttribute("expiring", evidence.expiringWithin(props.expiryAlertDays()));
        java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                .withZone(clock.getZone());
        model.addAttribute("alerts", evidence.alerts().stream()
                .sorted(Comparator.comparingLong(Alert::createdMs).reversed())
                .map(a -> new AlertRow(a.kind(), a.message(), fmt.format(java.time.Instant.ofEpochMilli(a.createdMs()))))
                .toList());
        model.addAttribute("days", props.expiryAlertDays());
        model.addAttribute("today", today());
        model.addAttribute("page", "alerts");
        return "app/alerts";
    }

    // ------------------------------------------------------------------ audit (QA2)

    @GetMapping("/findings")
    public String findings(Model model) {
        model.addAttribute("findings", scanner.scanAll(today()));
        model.addAttribute("today", today());
        model.addAttribute("page", "findings");
        return "app/findings";
    }

    // ------------------------------------------------------------------ passports by audience (FR8)

    @GetMapping("/passports")
    public String passportList(Authentication auth, Model model) {
        model.addAttribute("passports", visiblePassports(callers.resolve(auth)));
        model.addAttribute("page", "passports");
        return "app/passports";
    }

    @GetMapping("/passports/{key}")
    public String passport(@PathVariable String key, @RequestParam(required = false) Integer v,
                           Authentication auth, Model model) {
        Caller caller = callers.resolve(auth);
        PassportView mine = passports.read(key, v, caller); // 404 for another brand's passport
        PassportView pub = publicPassports.get(key, mine.version()).view();
        Map<String, Set<String>> publicFields = new java.util.HashMap<>();
        for (SectionView s : pub.sections()) {
            publicFields.put(s.key(), new HashSet<>(s.fields().keySet()));
        }
        List<Section> sections = new ArrayList<>();
        int hidden = 0;
        for (SectionView s : mine.sections()) {
            List<Row> rows = new ArrayList<>();
            Set<String> visible = publicFields.getOrDefault(s.key(), Set.of());
            for (Map.Entry<String, Object> f : s.fields().entrySet()) {
                if (f.getValue() == null) {
                    continue;
                }
                boolean confidential = !visible.contains(f.getKey());
                hidden += confidential ? 1 : 0;
                rows.add(new Row(PublicPassportController.label(f.getKey()),
                        PublicPassportController.text(f.getKey(), f.getValue()), confidential));
            }
            if (!rows.isEmpty()) {
                sections.add(new Section(s.title(), rows));
            }
        }
        model.addAttribute("view", mine);
        model.addAttribute("sections", sections);
        model.addAttribute("hiddenCount", hidden);
        model.addAttribute("audience", mine.audience().name().charAt(0) + mine.audience().name().substring(1).toLowerCase());
        model.addAttribute("versions", publicPassports.versions(key));
        model.addAttribute("page", "passports");
        return "app/passport";
    }

    @GetMapping("/denied")
    public String denied(Model model) {
        model.addAttribute("page", "");
        return "app/denied";
    }

    @ExceptionHandler(NotFoundException.class)
    public ModelAndView notFound(Authentication auth) {
        ModelAndView mv = new ModelAndView("app/notfound", HttpStatus.NOT_FOUND);
        mv.addObject("me", me(auth));
        mv.addObject("page", "");
        return mv;
    }

    /**
     * Lots grouped by depth and ordered as production runs: sources first, finished goods last. A backward trace
     * starts at the product, so its deepest level comes first; a forward trace starts at the source.
     */
    static List<Level> levels(TraceResult r) {
        java.util.TreeMap<Integer, List<TraceService.TraceNode>> byDepth = new java.util.TreeMap<>();
        r.nodes().forEach(n -> byDepth.computeIfAbsent(n.depth(), d -> new ArrayList<>()).add(n));
        boolean backward = "BACKWARD".equalsIgnoreCase(r.direction());
        List<Level> out = new ArrayList<>();
        byDepth.forEach((d, nodes) -> out.add(new Level(d,
                d == 0 ? "Traced lot" : (backward ? d + (d == 1 ? " step before" : " steps before")
                        : d + (d == 1 ? " step after" : " steps after")), nodes)));
        if (backward) {
            java.util.Collections.reverse(out);
        }
        return out;
    }

    /** The passports this caller may open: all for an auditor, a brand's own for a brand, none for a factory. */
    private List<PassportLink> visiblePassports(Caller caller) {
        List<PassportLink> out = new ArrayList<>();
        for (PassportSummary p : publicPassports.catalogue()) {
            try {
                PassportView v = passports.read(p.key(), null, caller);
                out.add(new PassportLink(p.key(), p.style(), p.brand(), v.version()));
            } catch (NotFoundException hidden) {
                // another brand's passport: not listed, exactly as the API answers 404
            }
        }
        out.sort(Comparator.comparing(PassportLink::key));
        return out;
    }
}
