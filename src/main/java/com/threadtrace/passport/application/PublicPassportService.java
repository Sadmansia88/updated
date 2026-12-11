package com.threadtrace.passport.application;

import com.threadtrace.passport.domain.PassportView;
import com.threadtrace.passport.domain.PublicPassportView;
import com.threadtrace.shared.NotFoundException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

/**
 * Delivery of the public passport (QA4). The database is the source; when it fails, the cached public view
 * answers instead, so consumers scanning a QR code still get a passport.
 */
@Service
public class PublicPassportService {

    public record Served(PublicPassportView view, boolean fromCache) {
    }

    private final AudienceRestrictedPassportAccess access;
    private final PublicPassportCache cache;

    public PublicPassportService(AudienceRestrictedPassportAccess access, PublicPassportCache cache) {
        this.access = access;
        this.cache = cache;
    }

    public Served get(String key, Integer version) {
        try {
            PassportView view = access.readPublic(key, version);
            PublicPassportView pub = (PublicPassportView) view;
            cache.put(pub);
            return new Served(pub, false);
        } catch (DataAccessException | TransactionException e) {
            return (version == null ? cache.latest(key) : cache.version(key, version))
                    .map(v -> new Served(v, true))
                    .orElseThrow(() -> new NotFoundException("Passport " + key + " is temporarily unavailable"));
        }
    }
}
