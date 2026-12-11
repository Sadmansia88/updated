package com.threadtrace.registry.infra.web;

import com.threadtrace.registry.application.RegistryService;
import com.threadtrace.registry.domain.RegistryModels.*;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
public class RegistryController {
    private final RegistryService registry;

    public RegistryController(RegistryService registry) {
        this.registry = registry;
    }

    public record BrandRequest(String code, String name) {
    }

    public record PartyRequest(String code, String name, String kind, String supplierType, String country,
                               String city, String addressExact, Integer workerCount, Double lat, Double lon) {
    }

    public record LineRequest(String code, String name) {
    }

    public record StyleRequest(String code, String brandCode, String name, String care, String repair,
                               String endOfLife) {
    }

    public record ShipmentRequest(String ref, String brandCode, String buyerName, String destinationCountry,
                                  LocalDate shippedOn) {
    }

    @PostMapping("/brands")
    public Brand brand(@RequestBody BrandRequest r) {
        return registry.createBrand(r.code(), r.name());
    }

    @PostMapping("/parties")
    public Party party(@RequestBody PartyRequest r) {
        return registry.createParty(new Party(0, r.code(), r.name(), r.kind(), r.supplierType(), r.country(),
                r.city(), r.addressExact(), r.workerCount(), r.lat(), r.lon()));
    }

    @GetMapping("/parties")
    public List<Party> parties() {
        return registry.parties();
    }

    @GetMapping("/parties/{code}")
    public Party party(@PathVariable String code) {
        return registry.party(code);
    }

    @PostMapping("/parties/{factory}/lines")
    public ProductionLine line(@PathVariable String factory, @RequestBody LineRequest r) {
        return registry.createLine(factory, r.code(), r.name());
    }

    @GetMapping("/parties/{factory}/lines")
    public List<ProductionLine> lines(@PathVariable String factory) {
        return registry.lines(factory);
    }

    @PostMapping("/styles")
    public Style style(@RequestBody StyleRequest r) {
        return registry.createStyle(r.code(), r.brandCode(), r.name(), r.care(), r.repair(), r.endOfLife());
    }

    @PostMapping("/shipments")
    public Shipment shipment(@RequestBody ShipmentRequest r) {
        return registry.createShipment(r.ref(), r.brandCode(), r.buyerName(), r.destinationCountry(), r.shippedOn());
    }
}
