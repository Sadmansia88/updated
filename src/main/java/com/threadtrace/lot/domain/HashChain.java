package com.threadtrace.lot.domain;

import com.threadtrace.shared.Hashing;

/** FR10: each event's hash covers the previous hash, so changing any past event breaks every later hash. */
public final class HashChain {
    public static final String GENESIS = "0".repeat(64);

    private HashChain() {
    }

    public static String hash(String prevHash, String lotCode, int seq, String type, long occurredMs,
                              double quantity, String unit, String inputs, String payload) {
        return Hashing.sha256(String.join("|", prevHash, lotCode, Integer.toString(seq), type,
                Long.toString(occurredMs), Double.toString(quantity), unit,
                inputs == null ? "" : inputs, payload == null ? "" : payload));
    }
}
