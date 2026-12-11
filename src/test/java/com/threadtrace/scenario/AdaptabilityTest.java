package com.threadtrace.scenario;

import com.threadtrace.IntegrationSupport;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import com.threadtrace.config.TtProperties;
import com.threadtrace.passport.application.PassportContext;
import com.threadtrace.passport.application.PassportContributor;
import com.threadtrace.passport.application.PassportService;
import com.threadtrace.passport.domain.PassportSection;
import com.threadtrace.demo.DemoDataService;
import com.threadtrace.shared.Audience;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static com.threadtrace.IntegrationSupport.H2_OPTIONS;
import static com.threadtrace.IntegrationSupport.URL;
import static org.junit.jupiter.api.Assertions.*;

/**
 * QA5: a new certificate type, process step and emission factor arrive through configuration alone (properties below,
 * no production code touched), and a new passport field arrives as one new bean.
 */
@SpringBootTest(properties = {URL + "adapt" + H2_OPTIONS,
        "threadtrace.steps.embroider.label=Embroider",
        "threadtrace.steps.embroider.kind=TRANSFORM",
        "threadtrace.steps.embroider.max-loss-pct=1",
        "threadtrace.steps.embroider.mode=BLOCK",
        "threadtrace.evidence-types.bluesign.name=bluesign system partner",
        "threadtrace.evidence-types.bluesign.claim=NONE",
        "threadtrace.emission-factors.biogas=0.05"})
class AdaptabilityTest {
    @DynamicPropertySource
    static void dirs(DynamicPropertyRegistry registry) {
        IntegrationSupport.freshDirs(registry, "adapt");
    }

    @TestConfiguration
    static class ExtraField {
        @Bean
        @Order(95)
        PassportContributor warrantyContributor() {
            return ctx -> List.of(PassportSection.builder("warranty", "Warranty")
                    .field("warrantyYears", 2, Audience.PUBLIC).build());
        }
    }

    @Autowired TtProperties props;
    @Autowired DemoDataService demo;
    @Autowired PassportService passports;
    @Autowired Clock clock;

    @Test
    void newStepCertificateTypeAndEmissionFactorAreJustConfiguration() {
        assertNotNull(props.step("embroider"));
        assertEquals(1.0, props.step("embroider").maxLossPct());
        assertTrue(props.evidenceTypes().containsKey("bluesign"));
        assertEquals(0.05, props.factor("biogas"), 1e-9);
    }

    @Test
    void newPassportFieldNeedsOnlyANewContributor() {
        demo.load();
        passports.generateForShipment("SHP-001", LocalDate.now(clock));
        String json = passports.get("SHP-001-NJ-100", null).sections().toString();
        assertTrue(json.contains("warrantyYears"), json);
    }
}
