package com.threadtrace.integrity.infra.web;

import com.threadtrace.integrity.application.IntegrityService;
import com.threadtrace.integrity.application.IntegrityService.LotVerification;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/integrity")
public class IntegrityController {
    private final IntegrityService integrity;

    public IntegrityController(IntegrityService integrity) {
        this.integrity = integrity;
    }

    /** Recomputes the hash chain of one lot (FR10). Passport verification is at /api/public/verify/{key}. */
    @GetMapping("/lots/{code}")
    public LotVerification lot(@PathVariable String code) {
        return integrity.verifyLot(code);
    }
}
