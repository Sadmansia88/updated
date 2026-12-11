package com.threadtrace.scenario;

import com.threadtrace.IntegrationSupport;
import com.threadtrace.demo.DemoDataService;
import com.threadtrace.evidence.application.EvidenceService;
import com.threadtrace.evidence.application.EvidenceService.AttachEvidence;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static com.threadtrace.IntegrationSupport.H2_OPTIONS;
import static com.threadtrace.IntegrationSupport.URL;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The public website: pages open without login, link to each other, leak nothing and notice new versions. */
@SpringBootTest(properties = {URL + "site" + H2_OPTIONS})
@AutoConfigureMockMvc
class PublicSiteTest {
    @DynamicPropertySource
    static void dirs(DynamicPropertyRegistry registry) {
        IntegrationSupport.freshDirs(registry, "site");
    }

    @Autowired MockMvc mvc;
    @Autowired DemoDataService demo;
    @Autowired EvidenceService evidence;
    @Autowired Clock clock;

    @BeforeEach
    void seed() {
        demo.load();
    }

    private String page(String url) throws Exception {
        return mvc.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void homeListsEveryPassportAndLinksToIt() throws Exception {
        String home = page("/");
        for (String key : List.of("SHP-001-NJ-100", "SHP-002-NJ-200", "SHP-003-BJ-300")) {
            assertTrue(home.contains("href=\"/p/" + key + "\""), "home links to " + key);
        }
        assertTrue(home.contains("href=\"/brands/nordic-threads\""), home);
        assertTrue(home.contains("/js/live.js"), "pages load the live updater");
    }

    @Test
    void brandPageShowsOnlyThatBrand() throws Exception {
        String nordic = page("/brands/nordic-threads");
        assertTrue(nordic.contains("SHP-001-NJ-100") && nordic.contains("SHP-002-NJ-200"), nordic);
        assertFalse(nordic.contains("href=\"/p/SHP-003-BJ-300\""), "Berline's passport is not on Nordic's page");
    }

    @Test
    void passportPageShowsUnitsVersionsAndLinks() throws Exception {
        String passport = page("/p/SHP-002-NJ-200");
        assertTrue(passport.contains("20%"), "recycled content is shown with its unit");
        assertTrue(passport.contains("href=\"/p/SHP-002-NJ-200/verify\""), "links to the verification page");
        assertTrue(passport.contains("href=\"/brands/nordic-threads\""), "links to the brand");
        String verify = page("/p/SHP-002-NJ-200/verify");
        assertTrue(verify.contains("The records are unaltered"), verify);
    }

    @Test
    void missingPagesAnswerWithAPageOfTheSite() throws Exception {
        for (String url : List.of("/p/NOPE", "/p/NOPE/verify", "/brands/nope")) {
            mvc.perform(get(url)).andExpect(status().isNotFound())
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("See all passports")));
        }
    }

    @Test
    void noPageOfTheSiteLeaksConfidentialData() throws Exception {
        List<String> secrets = List.of(DemoDataService.CONF_ADDRESS, "SECRET-ADDR", String.valueOf(DemoDataService.CONF_WORKERS),
                String.valueOf(DemoDataService.CONF_PRICE), "unitPrice", "addressExact", "workerCount",
                "declaredRecycledPct", "declaredOrganicPct", "Rahim Garments", "Meghna Fabric", "Shanghai Recycled",
                "FAB-REC-1", "CUT-ORG-1", "evidenceFiles", "integrityRoot", "findings", "buyer");
        for (String url : List.of("/", "/brands/nordic-threads", "/brands/berline-basics", "/about",
                "/p/SHP-002-NJ-200", "/p/SHP-002-NJ-200/verify", "/api/public/passports")) {
            String text = page(url);
            for (String secret : secrets) {
                assertFalse(text.contains(secret), url + " leaks '" + secret + "'");
            }
        }
    }

    @Test
    void catalogueTagChangesWhenAPassportGetsANewVersion() throws Exception {
        String etag = mvc.perform(get("/api/public/passports")).andExpect(status().isOk()).andReturn()
                .getResponse().getHeader("ETag");
        assertNotNull(etag);
        mvc.perform(get("/api/public/passports").header("If-None-Match", etag)).andExpect(status().isNotModified());

        LocalDate today = LocalDate.now(clock);
        evidence.attach(new AttachEvidence("gots", "Control Union", "LOT", "FAB-ORG-2", today.minusDays(1),
                today.plusDays(300), null, 100.0, null), null, null);

        String json = mvc.perform(get("/api/public/passports").header("If-None-Match", etag))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(json.contains("\"key\":\"SHP-003-BJ-300\",\"version\":2"), json);
        String old = page("/p/SHP-003-BJ-300?v=1");
        assertTrue(old.contains("an older version"), "an old version says a newer one exists");
    }
}
