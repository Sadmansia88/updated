package com.threadtrace.passport.application.contributors;

import com.threadtrace.config.TtProperties;
import com.threadtrace.config.TtProperties.EvidenceTypeCfg;
import com.threadtrace.evidence.domain.Evidence;
import com.threadtrace.passport.application.PassportContext;
import com.threadtrace.passport.application.PassportContributor;
import com.threadtrace.passport.domain.PassportSection;
import com.threadtrace.shared.Audience;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;

/** Only certificates that are valid on the passport date are listed: an expired one drops out (FR5). */
@Component
@Order(40)
public class CertificationContributor implements PassportContributor {
    private final TtProperties props;

    public CertificationContributor(TtProperties props) {
        this.props = props;
    }

    @Override
    public List<PassportSection> contribute(PassportContext c) {
        Map<String, Map<String, Object>> certs = new TreeMap<>();
        List<Map<String, Object>> files = new ArrayList<>();
        for (Evidence e : c.validEvidence()) {
            if (e.result() != null) {
                continue; // laboratory reports are evidence for auditors, not certifications
            }
            EvidenceTypeCfg type = props.evidenceTypes().get(e.typeCode());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("standard", type == null ? e.typeCode() : type.name());
            m.put("issuer", e.issuer());
            m.put("validUntil", e.validTo().toString());
            certs.put(m.get("standard") + "|" + e.issuer() + "|" + e.validTo(), m);

            Map<String, Object> f = new LinkedHashMap<>();
            f.put("evidenceId", e.id());
            f.put("type", e.typeCode());
            f.put("file", e.fileName());
            files.add(f);
        }
        return List.of(PassportSection.builder("certifications", "Certifications")
                .field("certificates", certs.isEmpty() ? null : new ArrayList<>(certs.values()), Audience.PUBLIC)
                .field("evidenceFiles", files.isEmpty() ? null : files, Audience.BRAND)
                .build());
    }
}
