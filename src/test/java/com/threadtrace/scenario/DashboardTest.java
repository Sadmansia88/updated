package com.threadtrace.scenario;

import com.threadtrace.IntegrationSupport;
import com.threadtrace.demo.DemoDataService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;

import static com.threadtrace.IntegrationSupport.H2_OPTIONS;
import static com.threadtrace.IntegrationSupport.URL;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The partner dashboard: factory, brand and auditor sign in with a form and see trace, alerts
 * and audit findings (FR3, FR5, FR8) in the browser, each limited to what the role may see.
 */
@SpringBootTest(properties = {URL + "dash" + H2_OPTIONS})
@AutoConfigureMockMvc
class DashboardTest {
    @DynamicPropertySource
    static void dirs(DynamicPropertyRegistry registry) {
        IntegrationSupport.freshDirs(registry, "dash");
    }

    @Autowired MockMvc mvc;
    @Autowired DemoDataService demo;

    @BeforeEach
    void seed() {
        demo.load();
    }

    private MockHttpSession signIn(String user) throws Exception {
        MvcResult r = mvc.perform(formLogin("/login").user(user).password(user + "123"))
                .andExpect(redirectedUrl("/app")).andReturn();
        return (MockHttpSession) r.getRequest().getSession(false);
    }

    private String page(MockHttpSession s, String url) throws Exception {
        return mvc.perform(get(url).session(s)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void signedOutVisitorsAreSentToTheLoginPage() throws Exception {
        mvc.perform(get("/app")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
        mvc.perform(get("/login")).andExpect(status().isOk());
        mvc.perform(formLogin("/login").user("factory").password("wrong"))
                .andExpect(redirectedUrl("/login?error"));
        // The API keeps HTTP Basic and still answers 401, not a login redirect.
        mvc.perform(get("/api/audit/findings")).andExpect(status().isUnauthorized());
    }

    @Test
    void factoryTracesAndSeesAlertsButNotFindings() throws Exception {
        MockHttpSession s = signIn("factory");
        assertTrue(page(s, "/app").contains("Welcome, factory"));
        String back = page(s, "/app/trace?code=CTN-ORG-1&dir=back");
        for (String lot : new String[]{"CTN-ORG-1", "GAR-ORG-1", "CUT-ORG-1", "FAB-ORG-1"}) {
            assertTrue(back.contains(lot), "backward trace shows " + lot);
        }
        assertTrue(page(s, "/app/trace?code=FAB-ORG-1&dir=fwd").contains("CTN-ORG-1"));
        page(s, "/app/alerts");
        page(s, "/app/lots/CUT-ORG-2");
        mvc.perform(get("/app/findings").session(s)).andExpect(status().isForbidden());
        mvc.perform(get("/app/passports").session(s)).andExpect(status().isForbidden());
    }

    @Test
    void brandSeesOnlyItsOwnLotsAndPassports() throws Exception {
        MockHttpSession s = signIn("nordic");
        String lots = page(s, "/app/lots");
        assertTrue(lots.contains("CTN-ORG-1"));
        assertFalse(lots.contains("CTN-ORG-2"), "another brand's carton is hidden");
        mvc.perform(get("/app/lots/CTN-ORG-2").session(s)).andExpect(status().isNotFound());
        mvc.perform(get("/app/passports/SHP-003-BJ-300").session(s)).andExpect(status().isNotFound());
        String passport = page(s, "/app/passports/SHP-001-NJ-100");
        assertFalse(passport.contains("SECRET-ADDR"), "brands never see facility addresses");
        mvc.perform(get("/app/findings").session(s)).andExpect(status().isForbidden());
        mvc.perform(get("/app/alerts").session(s)).andExpect(status().isForbidden());
    }

    @Test
    void auditorSeesFindingsAndConfidentialFields() throws Exception {
        MockHttpSession s = signIn("auditor");
        String findings = page(s, "/app/findings");
        assertTrue(findings.contains("HIGH"), findings);
        assertFalse(findings.contains("No problems found."));
        String passport = page(s, "/app/passports/SHP-001-NJ-100");
        assertTrue(passport.contains("SECRET-ADDR"), "the auditor view includes addresses");
        assertTrue(passport.contains("not public"));
    }

    @Test
    void signOutEndsTheSession() throws Exception {
        MockHttpSession s = signIn("auditor");
        mvc.perform(post("/logout").session(s).with(csrf())).andExpect(redirectedUrl("/login?logout"));
        mvc.perform(get("/app/findings").session(s)).andExpect(status().is3xxRedirection());
    }
}
