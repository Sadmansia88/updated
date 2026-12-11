package com.threadtrace.importer.infra.web;

import com.threadtrace.importer.application.ImportService;
import com.threadtrace.importer.application.ImportService.Report;
import com.threadtrace.importer.domain.ImportKind;
import com.threadtrace.shared.RuleViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;

@RestController
@RequestMapping("/api/imports")
public class ImportController {
    private final ImportService service;

    public ImportController(ImportService service) {
        this.service = service;
    }

    /** kind is cutting-report or packing-list. */
    @PostMapping(value = "/{kind}", consumes = "multipart/form-data")
    public Report upload(@PathVariable String kind, @RequestParam("file") MultipartFile file, Authentication auth)
            throws IOException {
        ImportKind k;
        try {
            k = ImportKind.valueOf(kind.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            throw new RuleViolationException("UNKNOWN_IMPORT_KIND", "Use cutting-report or packing-list");
        }
        String name = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
        return service.run(k, name, file.getInputStream(), auth == null ? "import" : auth.getName());
    }

    @GetMapping("/{id}")
    public Report get(@PathVariable long id) {
        return service.report(id);
    }
}
