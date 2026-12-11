package com.threadtrace.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class AppConfig {

    /** One clock for the whole application, so tests and scans can reason about "today". */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
