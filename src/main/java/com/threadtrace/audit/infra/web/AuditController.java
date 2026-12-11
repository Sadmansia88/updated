package com.threadtrace.audit.infra.web;

import com.threadtrace.audit.application.Finding;
import com.threadtrace.audit.application.ProblemScanner;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/audit")
public class AuditController {
    private final ProblemScanner scanner;
    private final Clock clock;

    public AuditController(ProblemScanner scanner, Clock clock) {
        this.scanner = scanner;
        this.clock = clock;
    }

    @GetMapping("/findings")
    public List<Finding> findings(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return scanner.scanAll(asOf == null ? LocalDate.now(clock) : asOf);
    }
}
