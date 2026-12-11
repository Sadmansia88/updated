package com.threadtrace.shared;

/** The authenticated party behind a request, reduced to what the domain needs to know. */
public record Caller(Audience audience, String brandCode, boolean factory, String username) {

    public static Caller anonymous() {
        return new Caller(Audience.PUBLIC, null, false, "anonymous");
    }

    public boolean seesAllBrands() {
        return audience == Audience.AUDITOR || factory;
    }

    public boolean mayAccessBrand(String code) {
        return seesAllBrands() || (audience == Audience.BRAND && code != null && code.equals(brandCode));
    }
}
