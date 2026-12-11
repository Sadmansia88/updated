package com.threadtrace.passport.infra.web;

import com.threadtrace.passport.application.PassportAccess;
import com.threadtrace.passport.application.PassportService;
import com.threadtrace.passport.domain.PassportView;
import com.threadtrace.security.CallerResolver;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

/** Authenticated passport API: brands read their own passports, auditors read all, factories generate. */
@RestController
@RequestMapping("/api/passports")
public class PassportController {
    public record GeneratedPassport(String key, int version, boolean newVersion) {
    }

    private final PassportAccess access;
    private final PassportService service;
    private final CallerResolver callers;
    private final Clock clock;

    public PassportController(PassportAccess access, PassportService service, CallerResolver callers, Clock clock) {
        this.access = access;
        this.service = service;
        this.callers = callers;
        this.clock = clock;
    }

    @PostMapping("/generate")
    public List<GeneratedPassport> generate(@RequestParam String shipment, @RequestParam(required = false) String style,
                                            @RequestParam(required = false)
                                            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        LocalDate date = asOf == null ? LocalDate.now(clock) : asOf;
        List<PassportService.Published> published = style == null
                ? service.generateForShipment(shipment, date)
                : List.of(service.generate(shipment, style, date));
        return published.stream().map(p -> new GeneratedPassport(p.passport().key(), p.passport().version(), p.newVersion()))
                .collect(Collectors.toList());
    }

    @GetMapping("/{key}")
    public PassportView get(@PathVariable String key, @RequestParam(required = false) Integer version,
                            Authentication auth) {
        return access.read(key, version, callers.resolve(auth));
    }

    @GetMapping("/{key}/versions")
    public List<Integer> versions(@PathVariable String key, Authentication auth) {
        access.read(key, null, callers.resolve(auth)); // same access check as reading
        return service.versions(key);
    }
}
