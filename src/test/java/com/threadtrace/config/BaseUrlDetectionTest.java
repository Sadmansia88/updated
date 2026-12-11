package com.threadtrace.config;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** QR codes and verification links point to the site's own address on Render, in a codespace, or locally. */
class BaseUrlDetectionTest {
    @Test
    void renderAddressWins() {
        assertEquals("https://threadtrace.onrender.com",
                TtProperties.detectBaseUrl(Map.of("RENDER_EXTERNAL_URL", "https://threadtrace.onrender.com/")));
    }

    @Test
    void codespaceAddressIsBuiltFromItsName() {
        assertEquals("https://curly-enigma-8080.app.github.dev", TtProperties.detectBaseUrl(Map.of(
                "CODESPACE_NAME", "curly-enigma", "GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN", "app.github.dev")));
    }

    @Test
    void localhostOtherwise() {
        assertEquals("http://localhost:8080", TtProperties.detectBaseUrl(Map.of()));
    }
}
