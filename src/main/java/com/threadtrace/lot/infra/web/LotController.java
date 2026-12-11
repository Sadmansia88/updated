package com.threadtrace.lot.infra.web;

import com.threadtrace.lot.application.LotCommands.RecordEvent;
import com.threadtrace.lot.application.LotCommands.RecordedEvent;
import com.threadtrace.lot.application.LotEventService;
import com.threadtrace.lot.application.TraceService;
import com.threadtrace.lot.application.TraceService.LotView;
import com.threadtrace.lot.application.TraceService.TraceResult;
import com.threadtrace.security.CallerResolver;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class LotController {
    private final LotEventService events;
    private final TraceService trace;
    private final CallerResolver callers;

    public LotController(LotEventService events, TraceService trace, CallerResolver callers) {
        this.events = events;
        this.trace = trace;
        this.callers = callers;
    }

    /** FR2: record a receive, cut, sew, wash, dye, finish, pack, ship ... event. */
    @PostMapping("/events")
    public RecordedEvent record(@RequestBody RecordEvent command, Authentication auth) {
        return events.record(command, auth.getName());
    }

    @GetMapping("/lots/{code}")
    public LotView lot(@PathVariable String code, Authentication auth) {
        return trace.lot(code, callers.resolve(auth));
    }

    @GetMapping("/trace/backward/{code}")
    public TraceResult backward(@PathVariable String code, Authentication auth) {
        return trace.backward(code, callers.resolve(auth));
    }

    @GetMapping("/trace/forward/{code}")
    public TraceResult forward(@PathVariable String code, Authentication auth) {
        return trace.forward(code, callers.resolve(auth));
    }

    @GetMapping("/trace/backward/style/{styleCode}")
    public TraceResult backwardStyle(@PathVariable String styleCode, Authentication auth) {
        return trace.backwardStyle(styleCode, callers.resolve(auth));
    }
}
