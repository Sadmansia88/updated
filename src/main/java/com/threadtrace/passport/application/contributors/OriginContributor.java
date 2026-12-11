package com.threadtrace.passport.application.contributors;

import com.threadtrace.config.TtProperties;
import com.threadtrace.config.TtProperties.StepCfg;
import com.threadtrace.config.TtProperties.StepKind;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.domain.LotModels.LotEvent;
import com.threadtrace.passport.application.PassportContext;
import com.threadtrace.passport.application.PassportContributor;
import com.threadtrace.passport.domain.PassportSection;
import com.threadtrace.registry.domain.RegistryModels.Party;
import com.threadtrace.shared.Audience;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Origin by process step. Public: countries only. Brand: names and cities and its own purchase prices.
 * Auditor: exact addresses and worker counts. Those last three never leave the BRAND / AUDITOR views (FR8).
 */
@Component
@Order(30)
public class OriginContributor implements PassportContributor {
    private final TtProperties props;

    public OriginContributor(TtProperties props) {
        this.props = props;
    }

    @Override
    public List<PassportSection> contribute(PassportContext c) {
        Map<String, Set<String>> countriesByStep = new TreeMap<>();
        Map<String, Map<String, Object>> detail = new TreeMap<>();
        Map<String, Map<String, Object>> confidential = new TreeMap<>();
        List<Map<String, Object>> prices = new ArrayList<>();

        for (LotEvent e : c.events()) {
            StepCfg step = props.step(e.type());
            if (step == null || step.kind() == StepKind.SHIP || step.kind() == StepKind.CORRECTION) {
                continue;
            }
            Lot lot = c.ancestry().get(e.lotId());
            Long partyId = step.kind() == StepKind.RECEIVE && lot != null ? lot.supplierId() : e.facilityId();
            Party party = partyId == null ? null : c.parties().get(partyId);
            if (party == null) {
                continue;
            }
            String label = step.label() == null ? e.type() : step.label();
            countriesByStep.computeIfAbsent(label, k -> new TreeSet<>()).add(party.country());

            Map<String, Object> d = new LinkedHashMap<>();
            d.put("step", label);
            d.put("name", party.name());
            d.put("city", party.city());
            d.put("country", party.country());
            detail.put(label + "|" + party.code(), d);

            Map<String, Object> conf = new LinkedHashMap<>();
            conf.put("name", party.name());
            conf.put("addressExact", party.addressExact());
            conf.put("workerCount", party.workerCount());
            confidential.put(party.code(), conf);

            if (step.kind() == StepKind.RECEIVE && lot != null && lot.attributes().get("unitPrice") != null) {
                Map<String, Object> pr = new LinkedHashMap<>();
                pr.put("supplier", party.name());
                pr.put("lot", lot.code());
                pr.put("unitPrice", lot.attributes().get("unitPrice"));
                prices.add(pr);
            }
        }

        Map<String, List<String>> origin = new TreeMap<>();
        countriesByStep.forEach((k, v) -> origin.put(k, new ArrayList<>(v)));
        return List.of(PassportSection.builder("origin", "Origin by process step")
                .field("countryByStep", origin.isEmpty() ? null : origin, Audience.PUBLIC)
                .field("facilities", detail.isEmpty() ? null : new ArrayList<>(detail.values()), Audience.BRAND)
                .field("purchasePrices", prices.isEmpty() ? null : prices, Audience.BRAND)
                .field("facilityConfidential", confidential.isEmpty() ? null : new ArrayList<>(confidential.values()),
                        Audience.AUDITOR)
                .build());
    }
}
