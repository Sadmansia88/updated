package com.threadtrace.passport.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * One card of the public website: a few headline facts of a passport. Built only from the
 * {@link PublicPassportView}, so it can never hold more than the public passport already shows.
 */
public record PassportSummary(String key, int version, Instant generatedAt, String brand, String brandSlug,
                              String style, String styleCode, String destinationCountry, String shippedOn,
                              Double recycledPct, Double organicPct, int certificates, List<String> countries) {

    public static PassportSummary of(PublicPassportView v) {
        Map<String, Object> product = fields(v, "product");
        Map<String, Object> composition = fields(v, "composition");
        Map<String, Object> origin = fields(v, "origin");
        Map<String, Object> certs = fields(v, "certifications");

        TreeSet<String> countries = new TreeSet<>();
        if (origin.get("countryByStep") instanceof Map<?, ?> byStep) {
            for (Object c : byStep.values()) {
                if (c instanceof Collection<?> list) {
                    list.forEach(x -> countries.add(String.valueOf(x)));
                } else if (c != null) {
                    countries.add(String.valueOf(c));
                }
            }
        }
        int certificateCount = certs.get("certificates") instanceof Collection<?> list ? list.size() : 0;
        String brand = text(product.get("brand"));
        return new PassportSummary(v.passportKey(), v.version(), v.generatedAt(), brand, slug(brand),
                text(product.get("style")), text(product.get("styleCode")), text(product.get("destinationCountry")),
                text(product.get("shippedOn")), number(composition.get("recycledContentPct")),
                number(composition.get("organicContentPct")), certificateCount, new ArrayList<>(countries));
    }

    /** "Nordic Threads" becomes "nordic-threads", for brand page addresses. */
    public static String slug(String name) {
        if (name == null) {
            return "";
        }
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }

    private static Map<String, Object> fields(PublicPassportView v, String sectionKey) {
        return v.sections().stream().filter(s -> sectionKey.equals(s.key())).findFirst()
                .map(SectionView::fields).orElse(Map.of());
    }

    private static String text(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static Double number(Object o) {
        return o instanceof Number n ? n.doubleValue() : null;
    }
}
