package com.threadtrace.passport.application;

import com.threadtrace.passport.domain.PassportView;
import com.threadtrace.shared.Caller;

/** Subject of the Proxy pattern (FR8): read a passport as a caller, getting the view the caller is entitled to. */
public interface PassportAccess {
    PassportView read(String key, Integer version, Caller caller);
}
