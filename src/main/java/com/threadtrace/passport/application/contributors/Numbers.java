package com.threadtrace.passport.application.contributors;

final class Numbers {
    private Numbers() {
    }

    /** Rounded so the same data always produces the same passport content (and the same content hash). */
    static double round(double v, int digits) {
        double f = Math.pow(10, digits);
        return Math.round(v * f) / f;
    }
}
