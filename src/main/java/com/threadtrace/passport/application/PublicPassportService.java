package com.threadtrace.passport.application;

import com.threadtrace.passport.domain.PassportSummary;
import com.threadtrace.passport.domain.PassportView;
import com.threadtrace.passport.domain.PublicPassportView;
import com.threadtrace.passport.infra.jdbc.PassportRepository;
import com.threadtrace.shared.NotFoundException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import java.util.ArrayList;
import java.util.List;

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
    private final PassportRepository repo;

    public PublicPassportService(AudienceRestrictedPassportAccess access, PublicPassportCache cache,
                                 PassportRepository repo) {
        this.access = access;
        this.cache = cache;
        this.repo = repo;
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

    /** The latest public view of every passport, newest first: the catalogue of the public website. */
    public List<PassportSummary> catalogue() {
        List<PublicPassportView> views = new ArrayList<>();
        try {
            for (String key : repo.allKeys()) {
                views.add(get(key, null).view());
            }
        } catch (DataAccessException | TransactionException | NotFoundException e) {
            views = cache.allLatest();
        }
        return views.stream().map(PassportSummary::of)
                .sorted((a, b) -> b.generatedAt().compareTo(a.generatedAt())).toList();
    }

    /** The published version numbers of one passport, oldest first. */
    public List<Integer> versions(String key) {
        try {
            return repo.versions(key);
        } catch (DataAccessException | TransactionException e) {
            return cache.versions(key);
        }
    }
}
