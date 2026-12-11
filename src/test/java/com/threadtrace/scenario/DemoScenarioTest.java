package com.threadtrace.scenario;

import com.threadtrace.IntegrationSupport;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import com.threadtrace.audit.application.Finding;
import com.threadtrace.audit.application.ProblemScanner;
import com.threadtrace.demo.DemoDataService;
import com.threadtrace.evidence.application.EvidenceService;
import com.threadtrace.evidence.application.EvidenceService.AttachEvidence;
import com.threadtrace.evidence.application.ExpiryScanner;
import com.threadtrace.integrity.application.IntegrityService;
import com.threadtrace.passport.application.PassportService;
import com.threadtrace.passport.application.PublicPassportCache;
import com.threadtrace.passport.infra.jdbc.PassportRepository;
import com.threadtrace.shared.Db;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import static com.threadtrace.IntegrationSupport.H2_OPTIONS;
import static com.threadtrace.IntegrationSupport.URL;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the whole product against the seeded dataset with planted problems: QA2 (detection), QA3 (confidentiality),
 * traces (FR3), BLOCK rule (FR4), passport versioning (FR5, FR7), cache fallback (QA4) and tamper detection (FR10).
 */
@SpringBootTest(properties = {URL + "scenario" + H2_OPTIONS})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DemoScenarioTest {
    @DynamicPropertySource
    static void dirs(DynamicPropertyRegistry registry) {
        IntegrationSupport.freshDirs(registry, "scenario");
    }

    @Autowired MockMvc mvc;
    @Autowired DemoDataService demo;
    @Autowired ProblemScanner scanner;
    @Autowired PassportService passports;
    @Autowired PassportRepository passportRepo;
    @Autowired PublicPassportCache cache;
    @Autowired EvidenceService evidence;
    @Autowired ExpiryScanner expiry;
    @Autowired IntegrityService integrity;
    @Autowired Db db;
    @Autowired Clock clock;

    @BeforeEach
    void seed() {
        demo.load();
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private String body(MvcResult r) throws Exception {
        return r.getResponse().getContentAsString();
    }

    // ---------------------------------------------------------------- QA2

    @Test
    @Order(1)
    void everyPlantedProblemIsDetected() {
        List<Finding> findings = scanner.scanAll(today());
        assertHas(findings, "OVER_CLAIMED_RECYCLED", "FAB-REC-1");
        assertHas(findings, "EXPIRED_CERTIFICATE", "FAB-ORG-2");
        assertHas(findings, "MASS_BALANCE_VIOLATION", "CUT-ORG-2");
        assertHas(findings, "ORPHAN_LOT", "ORPHAN-1");
        assertTrue(findings.stream().noneMatch(f -> f.subject().contains("ORG-1")),
                "the clean organic tee must produce no finding");
    }

    private static void assertHas(List<Finding> all, String code, String subject) {
        assertTrue(all.stream().anyMatch(f -> f.code().equals(code) && f.subject().equals(subject)),
                () -> "missing " + code + " on " + subject + " in " + all);
    }

    @Test
    @Order(2)
    void passportsOnlyShowSupportedClaims() throws Exception {
        String over = body(mvc.perform(get("/api/public/passports/SHP-002-NJ-200")).andExpect(status().isOk()).andReturn());
        assertTrue(over.contains("\"recycledContentPct\":20"), "over-claimed 50% must be shown as the certified 20%: " + over);
        assertFalse(over.contains("\"recycledContentPct\":50"), "the declared value must not be shown as content");
        String expired = body(mvc.perform(get("/api/public/passports/SHP-003-BJ-300")).andExpect(status().isOk()).andReturn());
        // unsupported content is left out of the public passport, never shown as a claim (CompositionContributor)
        assertFalse(expired.contains("organicContentPct"), "expired certificate means no organic claim: " + expired);
        String clean = body(mvc.perform(get("/api/public/passports/SHP-001-NJ-100")).andExpect(status().isOk()).andReturn());
        assertTrue(clean.contains("\"organicContentPct\":100"), clean);
    }

    @Test
    @Order(3)
    void auditorEndpointListsFindingsButBrandCannotReadIt() throws Exception {
        mvc.perform(get("/api/audit/findings").with(httpBasic("auditor", "auditor123"))).andExpect(status().isOk());
        mvc.perform(get("/api/audit/findings").with(httpBasic("nordic", "nordic123"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/audit/findings")).andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- QA3

    @Test
    @Order(4)
    void publicSurfaceContainsNoConfidentialValue() throws Exception {
        List<String> publicUrls = List.of("/p/SHP-001-NJ-100", "/p/SHP-002-NJ-200", "/p/SHP-003-BJ-300",
                "/api/public/passports/SHP-001-NJ-100", "/api/public/passports/SHP-002-NJ-200",
                "/api/public/passports/SHP-003-BJ-300", "/api/public/verify/SHP-001-NJ-100");
        List<String> secrets = List.of(DemoDataService.CONF_ADDRESS, "SECRET-ADDR", String.valueOf(DemoDataService.CONF_WORKERS),
                String.valueOf(DemoDataService.CONF_PRICE), "unitPrice", "addressExact", "workerCount", "declaredRecycledPct",
                "declaredOrganicPct", "Rahim Garments", "Meghna Fabric", "Shanghai Recycled", "FAB-REC-1", "CUT-ORG-1",
                "evidenceFiles", "integrityRoot", "findings");
        for (String url : publicUrls) {
            String text = body(mvc.perform(get(url)).andExpect(status().isOk()).andReturn());
            for (String secret : secrets) {
                assertFalse(text.contains(secret), url + " leaks '" + secret + "'");
            }
        }
    }

    @Test
    @Order(5)
    void brandSeesItsOwnPassportButNotAnotherBrands() throws Exception {
        String own = body(mvc.perform(get("/api/passports/SHP-001-NJ-100").with(httpBasic("nordic", "nordic123")))
                .andExpect(status().isOk()).andReturn());
        assertTrue(own.contains("Meghna Fabric Mill") || own.contains("Narayanganj"), own);
        assertFalse(own.contains("SECRET-ADDR"), "a brand never sees exact addresses");
        assertFalse(own.contains(String.valueOf(DemoDataService.CONF_WORKERS)), "a brand never sees worker counts");
        mvc.perform(get("/api/passports/SHP-003-BJ-300").with(httpBasic("nordic", "nordic123")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/passports/SHP-001-NJ-100").with(httpBasic("berline", "berline123")))
                .andExpect(status().isNotFound());
    }

    @Test
    @Order(6)
    void auditorSeesConfidentialFields() throws Exception {
        String text = body(mvc.perform(get("/api/passports/SHP-002-NJ-200").with(httpBasic("auditor", "auditor123")))
                .andExpect(status().isOk()).andReturn());
        assertTrue(text.contains("declaredRecycledPct"), text);
        assertTrue(text.contains("SECRET-ADDR"), text);
    }

    @Test
    @Order(7)
    void crossBrandLotAndTraceAccessIsRefused() throws Exception {
        mvc.perform(get("/api/lots/CTN-ORG-2").with(httpBasic("nordic", "nordic123"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/trace/backward/CTN-ORG-2").with(httpBasic("nordic", "nordic123"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/trace/forward/FAB-ORG-2").with(httpBasic("nordic", "nordic123"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/lots/CTN-ORG-1").with(httpBasic("nordic", "nordic123"))).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- FR3

    @Test
    @Order(8)
    void backwardAndForwardTraceReachTheOtherEnd() throws Exception {
        String back = body(mvc.perform(get("/api/trace/backward/CTN-ORG-1").with(httpBasic("nordic", "nordic123")))
                .andExpect(status().isOk()).andReturn());
        for (String lot : List.of("CTN-ORG-1", "GAR-ORG-1", "CUT-ORG-1", "FAB-ORG-1")) {
            assertTrue(back.contains(lot), "backward trace misses " + lot);
        }
        String forward = body(mvc.perform(get("/api/trace/forward/FAB-ORG-1").with(httpBasic("nordic", "nordic123")))
                .andExpect(status().isOk()).andReturn());
        assertTrue(forward.contains("CTN-ORG-1") && forward.contains("SHP-001"), forward);
        String style = body(mvc.perform(get("/api/trace/backward/style/NJ-200").with(httpBasic("nordic", "nordic123")))
                .andExpect(status().isOk()).andReturn());
        assertTrue(style.contains("FAB-REC-1"), style);
    }

    // ---------------------------------------------------------------- FR4

    @Test
    @Order(9)
    void blockedStepIsRefusedWith422AndLeavesNothingBehind() throws Exception {
        String json = """
                {"type":"sew","facilityCode":"DHK-FAC","lineCode":"L1",
                 "inputs":[{"lotCode":"CUT-REC-1","quantity":10}],
                 "outputs":[{"lotCode":"GAR-TOO-SMALL","unit":"PIECE","quantity":5,"unitMassKg":0.45,"styleCode":"NJ-200"}]}""";
        mvc.perform(post("/api/events").with(httpBasic("factory", "factory123")).contentType(MediaType.APPLICATION_JSON)
                .content(json)).andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/lots/GAR-TOO-SMALL").with(httpBasic("auditor", "auditor123"))).andExpect(status().isNotFound());
    }

    @Test
    @Order(10)
    void brandCannotPostEvents() throws Exception {
        mvc.perform(post("/api/events").with(httpBasic("nordic", "nordic123")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"receive\"}")).andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- FR5 / FR7

    @Test
    @Order(11)
    void newCertificateCreatesANewPassportVersionAndKeepsTheOldOne() {
        String key = "SHP-002-NJ-200";
        assertEquals(List.of(1), passportRepo.versions(key));
        evidence.attach(new AttachEvidence("grs", "Textile Exchange", "LOT", "FAB-REC-1", today().minusDays(1),
                today().plusDays(200), 50.0, null, null), "grs-50.pdf", new ByteArrayInputStream(new byte[]{1}));
        assertEquals(List.of(1, 2), passportRepo.versions(key));
        String v1 = passports.get(key, 1).sections().toString();
        String v2 = passports.get(key, 2).sections().toString();
        assertNotEquals(v1, v2, "the content must differ between versions");
        assertTrue(cache.latest(key).orElseThrow().version() == 2);
    }

    @Test
    @Order(12)
    void regeneratingWithoutChangePublishesNoNewVersion() {
        PassportService.Published again = passports.generate("SHP-001", "NJ-100", today());
        assertFalse(again.newVersion());
    }

    @Test
    @Order(13)
    void expiringCertificatesRaiseAlertsAndRecalculatePassports() {
        int before = passportRepo.versions("SHP-001-NJ-100").size();
        ExpiryScanner.ScanResult near = expiry.scan(today().plusDays(250));
        assertFalse(near.newlyExpiring().isEmpty(), "a certificate ending within 30 days must raise an expiring alert");
        expiry.scan(today().plusDays(270));
        assertTrue(passportRepo.versions("SHP-001-NJ-100").size() > before,
                "an expired certificate must recalculate the passports that rely on it");
    }

    // ---------------------------------------------------------------- QA4

    @Test
    @Order(14)
    void publicPassportIsServedFromCacheWhenTheDatabaseIsDown() throws Exception {
        db.jdbc().sql("ALTER TABLE passport RENAME TO passport_offline").update();
        try {
            MvcResult page = mvc.perform(get("/p/SHP-001-NJ-100")).andExpect(status().isOk()).andReturn();
            assertEquals("cache", page.getResponse().getHeader("X-Served-From"));
            assertNotNull(page.getResponse().getHeader("ETag"));
            mvc.perform(get("/api/public/passports/SHP-001-NJ-100")).andExpect(status().isOk());
        } finally {
            db.jdbc().sql("ALTER TABLE passport_offline RENAME TO passport").update();
        }
        MvcResult back = mvc.perform(get("/p/SHP-001-NJ-100")).andReturn();
        assertEquals("database", back.getResponse().getHeader("X-Served-From"));
    }

    @Test
    @Order(15)
    void conditionalRequestsAnswer304() throws Exception {
        String etag = mvc.perform(get("/p/SHP-001-NJ-100")).andReturn().getResponse().getHeader("ETag");
        mvc.perform(get("/p/SHP-001-NJ-100").header("If-None-Match", etag)).andExpect(status().isNotModified());
    }

    @Test
    @Order(16)
    void qrCodeIsAPng() throws Exception {
        MvcResult r = mvc.perform(get("/p/SHP-001-NJ-100/qr.png")).andExpect(status().isOk()).andReturn();
        byte[] png = r.getResponse().getContentAsByteArray();
        assertTrue(png.length > 100 && png[1] == 'P' && png[2] == 'N' && png[3] == 'G');
    }

    // ---------------------------------------------------------------- FR10 (last: it damages the data)

    @Test
    @Order(99)
    void tamperingWithAnEventIsDetectedAndBreaksVerification() throws Exception {
        String ok = body(mvc.perform(get("/api/public/verify/SHP-002-NJ-200")).andExpect(status().isOk()).andReturn());
        assertTrue(ok.contains("\"valid\":true"), ok);
        assertTrue(integrity.verifyLot("CUT-REC-1").valid());

        db.jdbc().sql("UPDATE lot_event SET quantity = quantity + 1 WHERE lot_id = (SELECT id FROM lot WHERE code = 'CUT-REC-1')")
                .update();

        assertFalse(integrity.verifyLot("CUT-REC-1").valid(), "a changed event must break its hash chain");
        String bad = body(mvc.perform(get("/api/public/verify/SHP-002-NJ-200")).andExpect(status().isOk()).andReturn());
        assertTrue(bad.contains("\"valid\":false"), bad);
        List<String> problems = integrity.verifyLot("CUT-REC-1").problems();
        assertFalse(problems.isEmpty());
        assertEquals(problems.stream().collect(Collectors.toSet()).size(), problems.size());
    }
}
