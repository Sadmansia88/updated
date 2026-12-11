package com.threadtrace.evidence.infra.web;

import com.threadtrace.config.TtProperties;
import com.threadtrace.evidence.application.EvidenceService;
import com.threadtrace.evidence.application.EvidenceService.AttachEvidence;
import com.threadtrace.evidence.application.ExpiryScanner;
import com.threadtrace.evidence.application.ExpiryScanner.ScanResult;
import com.threadtrace.evidence.domain.Alert;
import com.threadtrace.evidence.domain.Evidence;
import org.springframework.core.io.InputStreamResource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/evidence")
public class EvidenceController {
    private final EvidenceService evidence;
    private final ExpiryScanner scanner;
    private final TtProperties props;
    private final Clock clock;

    public EvidenceController(EvidenceService evidence, ExpiryScanner scanner, TtProperties props, Clock clock) {
        this.evidence = evidence;
        this.scanner = scanner;
        this.props = props;
        this.clock = clock;
    }

    /** Multipart: part "meta" is JSON, part "file" is the certificate or report (optional). */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Evidence attach(@RequestPart("meta") AttachEvidence meta,
                           @RequestPart(value = "file", required = false) MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            return evidence.attach(meta, null, null);
        }
        return evidence.attach(meta, file.getOriginalFilename(), file.getInputStream());
    }

    /** Metadata only, for clients that have no file to upload. */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public Evidence attachJson(@RequestBody AttachEvidence meta) {
        return evidence.attach(meta, null, null);
    }

    @GetMapping
    public List<Evidence> forScope(@RequestParam String scopeType, @RequestParam String scopeCode) {
        return evidence.forScope(scopeType, scopeCode);
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<InputStreamResource> file(@PathVariable long id) {
        Evidence e = evidence.get(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("Content-Disposition", "attachment; filename=\"" + (e.fileName() == null ? "evidence" : e.fileName()) + "\"")
                .body(new InputStreamResource(evidence.openFile(id)));
    }

    /** Certificates that expire within the alert window (default 30 days). */
    @GetMapping("/expiring")
    public List<Evidence> expiring(@RequestParam(required = false) Integer days) {
        return evidence.expiringWithin(days == null ? props.expiryAlertDays() : days);
    }

    @GetMapping("/alerts")
    public List<Alert> alerts() {
        return evidence.alerts();
    }

    @PostMapping("/scan")
    public ScanResult scan(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return scanner.scan(asOf == null ? LocalDate.now(clock) : asOf);
    }
}
