package com.threadtrace.footprint.infra.web;

import com.threadtrace.footprint.application.FootprintService;
import com.threadtrace.footprint.domain.Footprint;
import com.threadtrace.lot.application.TraceService;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.security.CallerResolver;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/footprint")
public class FootprintController {
    public record FootprintView(String lot, String method, Footprint total, Footprint perPiece) {
    }

    private final FootprintService footprint;
    private final TraceService trace;
    private final CallerResolver callers;

    public FootprintController(FootprintService footprint, TraceService trace, CallerResolver callers) {
        this.footprint = footprint;
        this.trace = trace;
        this.callers = callers;
    }

    @GetMapping("/{lotCode}")
    public FootprintView of(@PathVariable String lotCode, Authentication auth) {
        Lot lot = trace.scopedLot(lotCode, callers.resolve(auth)); // brand scoping: 404 when not visible
        Footprint total = footprint.ofLot(lot);
        return new FootprintView(lotCode, footprint.method(), total, footprint.perPiece(lot, total));
    }
}
