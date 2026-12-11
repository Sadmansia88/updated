package com.threadtrace.passport.application;

import com.threadtrace.config.TtProperties;
import com.threadtrace.passport.domain.AudienceProjector;
import com.threadtrace.passport.domain.Passport;
import com.threadtrace.passport.domain.PassportView;
import com.threadtrace.passport.domain.StoredPassport;
import com.threadtrace.passport.infra.jdbc.PassportRepository;
import com.threadtrace.shared.Caller;
import com.threadtrace.shared.Json;
import com.threadtrace.shared.NotFoundException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** The real subject: loads a stored passport and projects it to the caller's audience, without any checks. */
@Component
public class DefaultPassportAccess implements PassportAccess {
    private final PassportRepository repo;
    private final TtProperties props;

    public DefaultPassportAccess(PassportRepository repo, TtProperties props) {
        this.repo = repo;
        this.props = props;
    }

    @Override
    @Transactional(readOnly = true)
    public PassportView read(String key, Integer version, Caller caller) {
        Optional<StoredPassport> stored = version == null ? repo.latest(key) : repo.version(key, version);
        StoredPassport s = stored.orElseThrow(() -> new NotFoundException("Passport " + key + " not found"));
        Passport passport = Json.read(s.content(), Passport.class);
        return AudienceProjector.project(passport, caller.audience(), props.publicBaseUrl() + "/api/public/verify/" + key);
    }
}
