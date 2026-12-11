package com.threadtrace.registry.application;

import com.threadtrace.registry.domain.RegistryModels.*;
import com.threadtrace.registry.infra.jdbc.RegistryRepository;
import com.threadtrace.shared.NotFoundException;
import com.threadtrace.shared.RuleViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/** FR1: register parties, factories, lines, brands, styles and shipments. */
@Service
@Transactional
public class RegistryService {
    private static final Set<String> KINDS = Set.of("SUPPLIER", "FACTORY");
    private static final Set<String> SUPPLIER_TYPES =
            Set.of("SPINNING_MILL", "FABRIC_MILL", "DYE_HOUSE", "WASH_PLANT", "TRIMS");

    private final RegistryRepository repo;

    public RegistryService(RegistryRepository repo) {
        this.repo = repo;
    }

    public Brand createBrand(String code, String name) {
        require(code, "code");
        require(name, "name");
        repo.insertBrand(code, name);
        return repo.brandByCode(code).orElseThrow();
    }

    public Party createParty(Party in) {
        require(in.code(), "code");
        require(in.name(), "name");
        require(in.country(), "country");
        if (!KINDS.contains(in.kind())) {
            throw new IllegalArgumentException("kind must be SUPPLIER or FACTORY");
        }
        if ("SUPPLIER".equals(in.kind()) && !SUPPLIER_TYPES.contains(in.supplierType())) {
            throw new IllegalArgumentException("supplierType must be one of " + SUPPLIER_TYPES);
        }
        repo.insertParty(in);
        return party(in.code());
    }

    public ProductionLine createLine(String factoryCode, String code, String name) {
        Party factory = party(factoryCode);
        if (!"FACTORY".equals(factory.kind())) {
            throw new RuleViolationException("NOT_A_FACTORY", factoryCode + " is not a factory");
        }
        repo.insertLine(factory.id(), code, name);
        return repo.lineByCode(code).orElseThrow();
    }

    public Style createStyle(String code, String brandCode, String name, String care, String repair, String eol) {
        Brand brand = brand(brandCode);
        repo.insertStyle(code, brand.id(), name, care, repair, eol);
        return style(code);
    }

    public Shipment createShipment(String ref, String brandCode, String buyer, String country, LocalDate on) {
        Brand brand = brand(brandCode);
        repo.insertShipment(ref, brand.id(), buyer, country, on);
        return shipment(ref);
    }

    public Brand brand(String code) {
        return repo.brandByCode(code).orElseThrow(() -> new NotFoundException("Unknown brand " + code));
    }

    public Brand brandById(long id) {
        return repo.brandById(id).orElseThrow(() -> new NotFoundException("Unknown brand id " + id));
    }

    public Party party(String code) {
        return repo.partyByCode(code).orElseThrow(() -> new NotFoundException("Unknown party " + code));
    }

    public Style style(String code) {
        return repo.styleByCode(code).orElseThrow(() -> new NotFoundException("Unknown style " + code));
    }

    public Shipment shipment(String ref) {
        return repo.shipmentByRef(ref).orElseThrow(() -> new NotFoundException("Unknown shipment " + ref));
    }

    public Shipment shipmentById(long id) {
        return repo.shipmentById(id).orElseThrow(() -> new NotFoundException("Unknown shipment id " + id));
    }

    public List<Party> parties() {
        return repo.allParties();
    }

    public List<ProductionLine> lines(String factoryCode) {
        return repo.linesOf(party(factoryCode).id());
    }

    private static void require(String v, String field) {
        if (v == null || v.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
    }
}
