package com.threadtrace.passport.application;

import com.threadtrace.integrity.application.IntegrityService;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.domain.LotModels.ShipmentItem;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import com.threadtrace.passport.domain.*;
import com.threadtrace.passport.infra.jdbc.PassportRepository;
import com.threadtrace.registry.domain.RegistryModels.Shipment;
import com.threadtrace.registry.infra.jdbc.RegistryRepository;
import com.threadtrace.config.TtProperties;
import com.threadtrace.shared.Audience;
import com.threadtrace.shared.Hashing;
import com.threadtrace.shared.Json;
import com.threadtrace.shared.NotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * FR7: generates passports per style and shipment, versions them, and publishes a new version only when the
 * content (or the integrity root) really changed. Sections come from the PassportContributor beans.
 */
@Service
@Transactional
public class PassportService {

    public record Published(Passport passport, boolean newVersion) {
    }

    public record PassportVerification(String passportKey, int version, boolean valid, boolean upToDate,
                                       String rootHash) {
    }

    private final PassportContextFactory contexts;
    private final List<PassportContributor> contributors;
    private final PassportRepository repo;
    private final LotRepository lots;
    private final RegistryRepository registry;
    private final IntegrityService integrity;
    private final TtProperties props;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    public PassportService(PassportContextFactory contexts, List<PassportContributor> contributors,
                           PassportRepository repo, LotRepository lots, RegistryRepository registry,
                           IntegrityService integrity, TtProperties props, ApplicationEventPublisher publisher,
                           Clock clock) {
        this.contexts = contexts;
        this.contributors = contributors;
        this.repo = repo;
        this.lots = lots;
        this.registry = registry;
        this.integrity = integrity;
        this.props = props;
        this.publisher = publisher;
        this.clock = clock;
    }

    public static String keyOf(String shipmentRef, String styleCode) {
        return shipmentRef + "-" + styleCode;
    }

    public Published generate(String shipmentRef, String styleCode, LocalDate asOf) {
        PassportContext ctx = contexts.build(shipmentRef, styleCode, asOf);
        String key = keyOf(shipmentRef, styleCode);
        List<PassportSection> sections = new ArrayList<>();
        for (PassportContributor c : contributors) {
            sections.addAll(c.contribute(ctx));
        }
        String contentHash = Hashing.sha256(Json.write(sections) + "|" + ctx.integrityRoot());
        Optional<StoredPassport> last = repo.latest(key);
        if (last.isPresent() && last.get().contentHash().equals(contentHash)) {
            return new Published(Json.read(last.get().content(), Passport.class), false);
        }
        int version = last.map(s -> s.version() + 1).orElse(1);
        Passport passport = PassportBuilder.create().key(key).version(version).shipment(shipmentRef)
                .style(styleCode).brand(ctx.brand().code())
                .generatedAt(clock.instant().truncatedTo(ChronoUnit.MILLIS))
                .integrityRoot(ctx.integrityRoot()).sections(sections).build();
        repo.insert(new StoredPassport(key, version, shipmentRef, styleCode, ctx.brand().code(),
                Json.write(passport), contentHash, ctx.integrityRoot(), Json.write(ctx.heads()), clock.millis()));
        PublicPassportView view = (PublicPassportView) AudienceProjector.project(passport, Audience.PUBLIC, verifyUrl(key));
        publisher.publishEvent(new PassportPublished(key, version, view));
        return new Published(passport, true);
    }

    /** One passport per style found in the shipment. */
    public List<Published> generateForShipment(String shipmentRef, LocalDate asOf) {
        Shipment shipment = registry.shipmentByRef(shipmentRef)
                .orElseThrow(() -> new NotFoundException("Unknown shipment " + shipmentRef));
        Set<String> styles = lots.shipmentItems(shipment.id()).stream().map(ShipmentItem::lot).map(Lot::styleCode)
                .filter(Objects::nonNull).collect(Collectors.toCollection(TreeSet::new));
        List<Published> out = new ArrayList<>();
        for (String style : styles) {
            out.add(generate(shipmentRef, style, asOf));
        }
        return out;
    }

    /** Recalculates only passports that already exist, e.g. after a certificate expired. */
    public List<Published> refreshExisting(Collection<String> shipmentRefs, LocalDate asOf) {
        List<Published> out = new ArrayList<>();
        for (String ref : shipmentRefs) {
            for (String key : repo.keysForShipment(ref)) {
                StoredPassport latest = repo.latest(key).orElseThrow();
                out.add(generate(latest.shipmentRef(), latest.styleCode(), asOf));
            }
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Passport get(String key, Integer version) {
        Optional<StoredPassport> s = version == null ? repo.latest(key) : repo.version(key, version);
        return Json.read(s.orElseThrow(() -> new NotFoundException("Passport " + key + " not found")).content(),
                Passport.class);
    }

    @Transactional(readOnly = true)
    public List<Integer> versions(String key) {
        return repo.versions(key);
    }

    /** FR10: proves that the events behind a passport version have not been altered since it was published. */
    @Transactional(readOnly = true)
    public PassportVerification verify(String key, Integer version) {
        StoredPassport s = (version == null ? repo.latest(key) : repo.version(key, version))
                .orElseThrow(() -> new NotFoundException("Passport " + key + " not found"));
        Map<String, Object> published = Json.map(s.lotHeads());
        List<Lot> covered = integrity.lotsByCodes(published.keySet());
        boolean valid = covered.size() == published.size();
        for (Lot lot : covered) {
            valid = valid && integrity.verifyLot(lot).valid()
                    && integrity.chainContains(lot, String.valueOf(published.get(lot.code())));
        }
        boolean upToDate = integrity.rootHash(integrity.heads(covered)).equals(s.integrityRoot());
        return new PassportVerification(key, s.version(), valid, valid && upToDate, s.integrityRoot());
    }

    public String verifyUrl(String key) {
        return props.publicBaseUrl() + "/api/public/verify/" + key;
    }
}
