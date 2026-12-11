package com.threadtrace.passport.application;

import com.threadtrace.passport.domain.PassportView;
import com.threadtrace.passport.infra.jdbc.PassportRepository;
import com.threadtrace.shared.Audience;
import com.threadtrace.shared.Caller;
import com.threadtrace.shared.NotFoundException;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Proxy pattern (FR8): stands in front of {@link DefaultPassportAccess} and decides who may read what.
 * Anyone may read the public view; an auditor reads all; a brand reads only its own passports.
 * Refusals look exactly like a missing passport, so another brand's passports cannot even be discovered.
 */
@Component
@Primary
public class AudienceRestrictedPassportAccess implements PassportAccess {
    private final DefaultPassportAccess target;
    private final PassportRepository repo;

    public AudienceRestrictedPassportAccess(DefaultPassportAccess target, PassportRepository repo) {
        this.target = target;
        this.repo = repo;
    }

    @Override
    public PassportView read(String key, Integer version, Caller caller) {
        switch (caller.audience()) {
            case PUBLIC:
            case AUDITOR:
                return target.read(key, version, caller);
            default:
                String owner = repo.brandCodeOf(key).orElse(null);
                if (caller.factory() || owner == null || !caller.mayAccessBrand(owner)) {
                    throw new NotFoundException("Passport " + key + " not found");
                }
                return target.read(key, version, caller);
        }
    }

    /** The public view is always available; used by the public delivery path. */
    public PassportView readPublic(String key, Integer version) {
        return target.read(key, version, new Caller(Audience.PUBLIC, null, false, "public"));
    }
}
