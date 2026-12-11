package com.threadtrace.demo;

import com.threadtrace.evidence.application.ExpiryScanner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/** Loads the demo dataset at start-up when the "demo" profile (threadtrace.demo-data=true) is active. */
@Component
@ConditionalOnProperty(name = "threadtrace.demo-data", havingValue = "true")
public class DemoDataRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataRunner.class);
    private final DemoDataService demo;
    private final ExpiryScanner expiry;
    private final Clock clock;

    public DemoDataRunner(DemoDataService demo, ExpiryScanner expiry, Clock clock) {
        this.demo = demo;
        this.expiry = expiry;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info(demo.load() ? "Demo dataset loaded" : "Demo dataset already present");
        // the nightly certificate scan, run once now so expiry alerts are visible right away (FR5)
        expiry.scan(LocalDate.now(clock));
    }
}
