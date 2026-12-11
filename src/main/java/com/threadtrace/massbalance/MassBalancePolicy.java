package com.threadtrace.massbalance;

import com.threadtrace.config.TtProperties;
import com.threadtrace.config.TtProperties.StepCfg;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * FR4: output mass must not exceed input mass (mass cannot be created) and must not fall below
 * input minus the allowed loss of that process step. Limits come from configuration.
 */
@Component
public class MassBalancePolicy {
    private final TtProperties props;

    public MassBalancePolicy(TtProperties props) {
        this.props = props;
    }

    public List<Violation> evaluate(String step, StepCfg cfg, double massInKg, double massOutKg) {
        List<Violation> out = new ArrayList<>();
        if (massInKg <= 0) {
            out.add(new Violation("INVALID_INPUT", "Input mass must be positive for step " + step));
            return out;
        }
        double tolerance = props.massTolerancePct() / 100.0;
        if (massOutKg > massInKg * (1 + tolerance)) {
            out.add(new Violation("MASS_CREATED", String.format(Locale.ROOT,
                    "%s output %.3f kg is more than input %.3f kg", step, massOutKg, massInKg)));
        }
        double lossPct = (1 - massOutKg / massInKg) * 100.0;
        if (lossPct > cfg.maxLossPct() + props.massTolerancePct()) {
            out.add(new Violation("LOSS_EXCEEDED", String.format(Locale.ROOT,
                    "%s loss %.2f%% exceeds the allowed %.2f%% (input %.3f kg, output %.3f kg)",
                    step, lossPct, cfg.maxLossPct(), massInKg, massOutKg)));
        }
        return out;
    }
}
