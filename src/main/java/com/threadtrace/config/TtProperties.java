package com.threadtrace.config;

import com.threadtrace.shared.ClaimType;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * All behaviour that must change "through configuration alone" (QA5): process steps and their loss limits,
 * certificate types, emission factors, allocation method, alert window, demo users.
 * Map keys are case-insensitive so YAML may use lower case while the API uses upper case.
 */
@ConfigurationProperties(prefix = "threadtrace")
public record TtProperties(
        Map<String, StepCfg> steps,
        Map<String, EvidenceTypeCfg> evidenceTypes,
        Map<String, Double> emissionFactors,
        String allocationMethod,
        Integer expiryAlertDays,
        Double massTolerancePct,
        String evidenceDir,
        String cacheDir,
        String publicBaseUrl,
        List<UserCfg> users) {

    public enum StepKind { RECEIVE, TRANSFORM, SHIP, CORRECTION }

    public enum RuleMode { BLOCK, FLAG }

    public record StepCfg(String label, StepKind kind, Double maxLossPct, RuleMode mode,
                          String outputKind, String outputUnit) {
        public StepCfg {
            kind = kind == null ? StepKind.TRANSFORM : kind;
            maxLossPct = maxLossPct == null ? 0.0 : maxLossPct;
            mode = mode == null ? RuleMode.BLOCK : mode;
        }
    }

    public record EvidenceTypeCfg(String name, ClaimType claim) {
        public EvidenceTypeCfg {
            claim = claim == null ? ClaimType.NONE : claim;
        }
    }

    public record UserCfg(String username, String password, String role, String brand) {
    }

    public TtProperties {
        steps = ci(steps);
        evidenceTypes = ci(evidenceTypes);
        emissionFactors = ci(emissionFactors);
        allocationMethod = allocationMethod == null ? "MASS" : allocationMethod;
        expiryAlertDays = expiryAlertDays == null ? 30 : expiryAlertDays;
        massTolerancePct = massTolerancePct == null ? 0.5 : massTolerancePct;
        evidenceDir = evidenceDir == null ? "data/evidence" : evidenceDir;
        cacheDir = cacheDir == null ? "data/public-cache" : cacheDir;
        publicBaseUrl = publicBaseUrl == null || publicBaseUrl.isBlank() ? detectBaseUrl(System.getenv())
                : publicBaseUrl.replaceAll("/+$", "");
        users = users == null ? List.of() : users;
    }

    /**
     * The address QR codes and verification links point to, when {@code threadtrace.public-base-url} is not set:
     * the site's own address on Render or in a GitHub codespace, otherwise localhost.
     */
    static String detectBaseUrl(Map<String, String> env) {
        String render = env.get("RENDER_EXTERNAL_URL");
        if (render != null && !render.isBlank()) {
            return render.replaceAll("/+$", "");
        }
        String codespace = env.get("CODESPACE_NAME");
        String domain = env.get("GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN");
        String port = env.getOrDefault("PORT", "8080");
        if (codespace != null && !codespace.isBlank() && domain != null && !domain.isBlank()) {
            return "https://" + codespace + "-" + port + "." + domain;
        }
        return "http://localhost:" + port;
    }

    private static <V> Map<String, V> ci(Map<String, V> in) {
        Map<String, V> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (in != null) {
            out.putAll(in);
        }
        return out;
    }

    public StepCfg step(String type) {
        return type == null ? null : steps.get(type);
    }

    public ClaimType claimOf(String evidenceTypeCode) {
        EvidenceTypeCfg cfg = evidenceTypeCode == null ? null : evidenceTypes.get(evidenceTypeCode);
        return cfg == null ? ClaimType.NONE : cfg.claim();
    }

    public List<String> receiveSteps() {
        return steps.entrySet().stream()
                .filter(e -> e.getValue().kind() == StepKind.RECEIVE)
                .map(e -> e.getKey().toUpperCase())
                .toList();
    }

    public double factor(String key) {
        if (key == null) {
            return 0.0;
        }
        Double f = emissionFactors.get(key);
        if (f == null) {
            throw new IllegalArgumentException("Unknown emission factor: " + key);
        }
        return f;
    }
}
