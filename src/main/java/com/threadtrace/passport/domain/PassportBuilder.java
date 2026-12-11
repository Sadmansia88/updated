package com.threadtrace.passport.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/** Builder pattern (FR7): assembles a passport from independently produced sections. */
public final class PassportBuilder {
    private String key;
    private int version = 1;
    private String shipmentRef;
    private String styleCode;
    private String brandCode;
    private Instant generatedAt;
    private String integrityRoot;
    private final List<PassportSection> sections = new ArrayList<>();

    private PassportBuilder() {
    }

    public static PassportBuilder create() {
        return new PassportBuilder();
    }

    public PassportBuilder key(String key) {
        this.key = key;
        return this;
    }

    public PassportBuilder version(int version) {
        this.version = version;
        return this;
    }

    public PassportBuilder shipment(String shipmentRef) {
        this.shipmentRef = shipmentRef;
        return this;
    }

    public PassportBuilder style(String styleCode) {
        this.styleCode = styleCode;
        return this;
    }

    public PassportBuilder brand(String brandCode) {
        this.brandCode = brandCode;
        return this;
    }

    public PassportBuilder generatedAt(Instant generatedAt) {
        this.generatedAt = generatedAt;
        return this;
    }

    public PassportBuilder integrityRoot(String integrityRoot) {
        this.integrityRoot = integrityRoot;
        return this;
    }

    public PassportBuilder sections(Collection<PassportSection> more) {
        sections.addAll(more);
        return this;
    }

    public Passport build() {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(shipmentRef, "shipmentRef");
        Objects.requireNonNull(styleCode, "styleCode");
        Objects.requireNonNull(brandCode, "brandCode");
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(integrityRoot, "integrityRoot");
        return new Passport(key, version, shipmentRef, styleCode, brandCode, generatedAt, integrityRoot,
                List.copyOf(sections));
    }
}
