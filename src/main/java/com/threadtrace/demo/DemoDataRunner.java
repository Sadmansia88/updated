package com.threadtrace.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Loads the demo dataset at start-up when the "demo" profile (threadtrace.demo-data=true) is active. */
@Component
@ConditionalOnProperty(name = "threadtrace.demo-data", havingValue = "true")
public class DemoDataRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataRunner.class);
    private final DemoDataService demo;

    public DemoDataRunner(DemoDataService demo) {
        this.demo = demo;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info(demo.load() ? "Demo dataset loaded" : "Demo dataset already present");
    }
}
