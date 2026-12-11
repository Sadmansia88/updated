package com.threadtrace.registry.domain;

import java.time.LocalDate;

/** FR1 and master data: parties, lines, brands, styles and shipments. */
public final class RegistryModels {
    private RegistryModels() {
    }

    public record Brand(long id, String code, String name) {
    }

    /** A supplier (mill, dye house, wash plant, trims) or a factory. Address and worker count are CONFIDENTIAL. */
    public record Party(long id, String code, String name, String kind, String supplierType, String country,
                        String city, String addressExact, Integer workerCount, Double lat, Double lon) {
    }

    public record ProductionLine(long id, long factoryId, String code, String name) {
    }

    public record Style(long id, String code, long brandId, String name, String care, String repair,
                        String endOfLife) {
    }

    public record Shipment(long id, String ref, long brandId, String buyerName, String destinationCountry,
                           LocalDate shippedOn) {
    }
}
