package com.threadtrace.passport.application;

import com.threadtrace.passport.domain.PassportSection;

import java.util.List;

/**
 * Extension point (QA5): a new passport field is a new Spring bean implementing this interface.
 * No lineage, mass-balance or claim code changes. Order sections with @Order.
 */
public interface PassportContributor {
    List<PassportSection> contribute(PassportContext context);
}
