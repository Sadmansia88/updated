package com.threadtrace.massbalance;

import com.threadtrace.config.TtProperties;
import com.threadtrace.config.TtProperties.RuleMode;
import com.threadtrace.config.TtProperties.StepCfg;
import com.threadtrace.config.TtProperties.StepKind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MassBalancePolicyTest {
    private final TtProperties props = new TtProperties(null, null, null, null, null, 0.5, null, null, null, null);
    private final MassBalancePolicy policy = new MassBalancePolicy(props);
    private final StepCfg sew = new StepCfg("Sew", StepKind.TRANSFORM, 3.0, RuleMode.BLOCK, "GARMENT", "PIECE");

    @Test
    void lossWithinLimitIsAccepted() {
        assertTrue(policy.evaluate("sew", sew, 100, 97.5).isEmpty());
    }

    @Test
    void lossBeyondLimitIsReported() {
        List<Violation> v = policy.evaluate("sew", sew, 100, 95);
        assertEquals(1, v.size());
        assertEquals("LOSS_EXCEEDED", v.get(0).code());
    }

    @Test
    void massCannotBeCreated() {
        List<Violation> v = policy.evaluate("sew", sew, 100, 101);
        assertEquals("MASS_CREATED", v.get(0).code());
    }

    @Test
    void roundingToleranceIsRespected() {
        assertTrue(policy.evaluate("sew", sew, 100, 100.4).isEmpty());
        assertTrue(policy.evaluate("sew", sew, 100, 96.6).isEmpty());
    }

    @Test
    void zeroInputIsInvalid() {
        assertEquals("INVALID_INPUT", policy.evaluate("sew", sew, 0, 0).get(0).code());
    }
}
