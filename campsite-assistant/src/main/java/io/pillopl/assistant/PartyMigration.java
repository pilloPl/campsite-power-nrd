package io.pillopl.assistant;

import io.pillopl.acceptance.world.PartyAcceptanceWorld;
import io.pillopl.party.Party;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.party.PartyId;
import io.pillopl.party.PartyRelationship;
import io.pillopl.party.RegisteredIdentifier;
import io.pillopl.party.RelationshipName;
import io.pillopl.party.Role;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Runs the commands of a transfer on a Party model through its world ({@link PartyAcceptanceWorld#continuing}), the
 * same way the seeder fills it. Nothing in the model is loosened to let the data in: a command that the model
 * already knows the same way is skipped, a command that would contradict what the model knows (the UID has another
 * holder, the campsite is already in another region, a name means two parties) is a problem and is not run.
 */
public class PartyMigration {

    /**
     * @param applied  commands run
     * @param skipped  commands the model knew already (with why)
     * @param problems commands not run (with why)
     * @param touched  names of the parties the commands are about (for the view of the parties)
     */
    public record Outcome(List<String> applied, List<String> skipped, List<String> problems, Set<String> touched) {

        public boolean clean() {
            return problems.isEmpty();
        }
    }

    public Outcome apply(PartyConfiguration model, List<TransferCommand> commands) {
        List<String> applied = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        Set<String> touched = new LinkedHashSet<>();
        for (TransferCommand command : commands) {
            String shown = command.shown();
            touched.addAll(namesIn(command));
            Check check;
            try {
                check = check(model, command);
            } catch (RuntimeException e) {
                check = Check.problem(e.getMessage());
            }
            if (check.problem() != null) {
                problems.add(shown + ": " + check.problem());
                continue;
            }
            if (check.known() != null) {
                skipped.add(shown + ": " + check.known());
                continue;
            }
            try {
                if (direct(model, command)) {
                    applied.add(shown);
                    continue;
                }
                long number = command.houseCardNumber() == null ? 1 : command.houseCardNumber();
                run(PartyAcceptanceWorld.continuing(model, number), command);
                applied.add(shown);
            } catch (PartyAcceptanceWorld.UnknownInWorld e) {
                problems.add(shown + ": nowy model tego nie zna (" + e.getMessage()
                        + ") - najpierw polecenie, które to zakłada");
            } catch (RuntimeException e) {
                problems.add(shown + ": " + e.getMessage());
            }
        }
        return new Outcome(applied, skipped, problems, touched);
    }

    private record Check(String known, String problem) {

        static Check go() {
            return new Check(null, null);
        }

        static Check known(String why) {
            return new Check(why, null);
        }

        static Check problem(String why) {
            return new Check(null, why);
        }
    }

    /**
     * Commands the world has no counterpart for, run on the Party API itself (the same calls the translator of the
     * migration makes): a place that is a campsite and a region at once (D01/P02), one more region membership of a
     * place (D06, flattened tree) and a staff card known only by its number (D12).
     *
     * @return whether the command was one of them
     */
    private static boolean direct(PartyConfiguration model, TransferCommand c) {
        switch (c.op()) {
            case "campsiteAndRegion" -> model.parties().registerOrganizationUnit(c.name(), Role.ACCEPTOR, Role.REGION);
            case "memberOfRegion" -> model.relationships().assign(place(model, c.name()).orElseThrow().id(),
                    named(model, c.region(), Role.REGION).orElseThrow().id(), RelationshipName.REGION_MEMBERSHIP);
            case "staffCard" -> {
                PartyId person = model.parties().registerPerson("Staff #" + c.houseCardNumber(), Set.of(Role.STAFF_MEMBER),
                        Set.of(RegisteredIdentifier.houseCardNumber(c.houseCardNumber()))).id();
                model.relationships().assign(place(model, c.name()).orElseThrow().id(), person,
                        RelationshipName.STAFF_ASSIGNMENT);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * A campsite or a region of the name.
     */
    static Optional<Party> place(PartyConfiguration model, String name) {
        List<Party> found = model.parties().all().stream()
                .filter(p -> p.name().equals(name) && (p.plays(Role.ACCEPTOR) || p.plays(Role.REGION))).toList();
        if (found.size() > 1) {
            throw new IllegalStateException("nazwa „" + name + "” oznacza w nowym modelu " + found.size() + " miejsca");
        }
        return found.stream().findFirst();
    }

    private static void run(PartyAcceptanceWorld world, TransferCommand c) {
        switch (c.op()) {
            case "region" -> world.region(c.name());
            case "campsite" -> world.campsite(c.name());
            case "campsiteIn" -> world.campsiteIn(c.name(), c.region());
            case "pedestal" -> world.pedestal(c.code(), c.campsite());
            case "issuer" -> world.issuer(c.name());
            case "issuerWithin" -> world.issuerWithin(c.name(), c.organization());
            case "issuerWithinTheNetwork" -> world.issuerWithinTheNetwork(c.name());
            case "agreementWithCampsite" -> world.agreementWithCampsite(c.issuer(), c.campsite());
            case "agreementWithRegion" -> world.agreementWithRegion(c.issuer(), c.region());
            case "guestCard" -> world.guestCard(c.uid(), c.issuer());
            case "networkCard" -> world.networkCard(c.uid());
            case "cardWithoutHolder" -> world.cardWithoutHolder(c.uid());
            default -> throw new IllegalArgumentException("nieznane polecenie " + c.op());
        }
    }

    private Check check(PartyConfiguration model, TransferCommand c) {
        if (c.op() == null || !TransferCommand.OPS.contains(c.op())) {
            return Check.problem("nieznane polecenie świata (dozwolone: " + String.join(", ", TransferCommand.OPS) + ")");
        }
        return switch (c.op()) {
            case "region" -> {
                require(c.name(), "name");
                if (named(model, c.name(), Role.ACCEPTOR).isPresent()) {
                    yield Check.problem("nazwa jest już kempingiem w nowym modelu");
                }
                yield named(model, c.name(), Role.REGION).isPresent() ? Check.known("region już jest") : Check.go();
            }
            case "campsite" -> {
                require(c.name(), "name");
                yield campsite(model, c.name(), null);
            }
            case "campsiteAndRegion" -> {
                require(c.name(), "name");
                Optional<Party> found = place(model, c.name());
                if (found.isEmpty()) {
                    yield Check.go();
                }
                yield found.get().plays(Role.ACCEPTOR) && found.get().plays(Role.REGION)
                        ? Check.known("miejsce (kemping i region) już jest")
                        : Check.problem("miejsce już jest w nowym modelu tylko jako " + (found.get().plays(Role.ACCEPTOR)
                        ? "kemping" : "region") + "; nowy model nie dodaje roli istniejącemu podmiotowi");
            }
            case "memberOfRegion" -> {
                require(c.name(), "name");
                require(c.region(), "region");
                Optional<Party> member = place(model, c.name());
                Optional<Party> region = named(model, c.region(), Role.REGION);
                if (member.isEmpty()) {
                    yield Check.problem("nowy model nie zna miejsca „" + c.name() + "” - najpierw je załóż");
                }
                if (region.isEmpty()) {
                    yield Check.problem("nowy model nie zna regionu „" + c.region() + "” - najpierw region/campsiteAndRegion");
                }
                if (member.get().id().equals(region.get().id())) {
                    yield Check.problem("miejsce nie może należeć do samego siebie");
                }
                yield model.relationships().from(member.get().id(), RelationshipName.REGION_MEMBERSHIP).stream()
                        .anyMatch(m -> m.to().equals(region.get().id())) ? Check.known("członkostwo już jest") : Check.go();
            }
            case "campsiteIn" -> {
                require(c.name(), "name");
                require(c.region(), "region");
                yield campsite(model, c.name(), c.region());
            }
            case "pedestal" -> {
                require(c.code(), "code");
                require(c.campsite(), "campsite");
                Optional<PartyId> standsAt = model.pedestals().campsiteOf(c.code());
                if (standsAt.isEmpty()) {
                    yield Check.go();
                }
                Optional<PartyId> campsite = named(model, c.campsite(), Role.ACCEPTOR).map(Party::id);
                yield campsite.equals(standsAt) ? Check.known("słupek już stoi na tym kempingu")
                        : Check.problem("słupek stoi już na innym kempingu (" + nameOf(model, standsAt.get()) + ")");
            }
            case "issuer" -> {
                require(c.name(), "name");
                Optional<Party> issuer = named(model, c.name(), Role.ISSUER);
                if (issuer.isEmpty()) {
                    yield Check.go();
                }
                yield model.relationships().from(issuer.get().id(), RelationshipName.ISSUER_MEMBERSHIP).isEmpty()
                        ? Check.known("wydawca już jest")
                        : Check.problem("ten wydawca jest już w nowym modelu jednostką innego wydawcy");
            }
            case "issuerWithin", "issuerWithinTheNetwork" -> {
                require(c.name(), "name");
                PartyId organization;
                if (c.op().equals("issuerWithin")) {
                    require(c.organization(), "organization");
                    Optional<Party> found = named(model, c.organization(), Role.ISSUER);
                    if (found.isEmpty()) {
                        yield Check.problem("nowy model nie zna wydawcy „" + c.organization()
                                + "” - najpierw issuer/issuerWithin dla niego");
                    }
                    organization = found.get().id();
                } else {
                    organization = model.network();
                }
                Optional<Party> unit = named(model, c.name(), Role.ISSUER);
                if (unit.isEmpty()) {
                    yield Check.go();
                }
                List<PartyRelationship> membership = model.relationships().from(unit.get().id(),
                        RelationshipName.ISSUER_MEMBERSHIP);
                yield membership.stream().anyMatch(m -> m.to().equals(organization))
                        ? Check.known("jednostka już jest w tej organizacji")
                        : Check.problem("wydawca o tej nazwie jest już w nowym modelu, ale nie w tej organizacji");
            }
            case "agreementWithCampsite", "agreementWithRegion" -> {
                require(c.issuer(), "issuer");
                String placeName = c.op().equals("agreementWithCampsite") ? c.campsite() : c.region();
                require(placeName, c.op().equals("agreementWithCampsite") ? "campsite" : "region");
                Role role = c.op().equals("agreementWithCampsite") ? Role.ACCEPTOR : Role.REGION;
                Optional<Party> issuer = named(model, c.issuer(), Role.ISSUER);
                Optional<Party> place = named(model, placeName, role);
                if (issuer.isEmpty() || place.isEmpty()) {
                    yield Check.go();
                }
                yield model.relationships().from(issuer.get().id(), RelationshipName.ACCEPTANCE_AGREEMENT).stream()
                        .anyMatch(a -> a.to().equals(place.get().id())) ? Check.known("umowa już jest") : Check.go();
            }
            case "guestCard", "networkCard" -> {
                require(c.uid(), "uid");
                PartyId issuer;
                if (c.op().equals("guestCard")) {
                    require(c.issuer(), "issuer");
                    Optional<Party> found = named(model, c.issuer(), Role.ISSUER);
                    if (found.isEmpty()) {
                        yield Check.go();
                    }
                    issuer = found.get().id();
                } else {
                    issuer = model.network();
                }
                Optional<Party> holder = model.parties().findOneBy(RegisteredIdentifier.cardUid(c.uid()));
                if (holder.isEmpty()) {
                    yield Check.go();
                }
                List<PartyRelationship> issuance = model.relationships().to(holder.get().id(),
                        RelationshipName.CARD_ISSUANCE);
                if (issuance.stream().anyMatch(i -> i.from().equals(issuer))) {
                    yield Check.known("karta o tym UID już jest, wydana przez tego wydawcę");
                }
                yield Check.problem("UID ma już posiadacza w nowym modelu (" + holder.get().name()
                        + (issuance.isEmpty() ? "" : ", karta wydawcy " + nameOf(model, issuance.getFirst().from()))
                        + "); w nowym modelu UID ma jednego posiadacza naraz");
            }
            case "cardWithoutHolder" -> {
                require(c.uid(), "uid");
                if (model.parties().findOneBy(RegisteredIdentifier.cardUid(c.uid())).isPresent()) {
                    yield Check.problem("karta o tym UID ma już posiadacza w nowym modelu");
                }
                yield model.cardsWithoutHolder().contains(c.uid()) ? Check.known("karta bez posiadacza już jest")
                        : Check.go();
            }
            case "staffCard" -> {
                require(c.name(), "name");
                if (c.houseCardNumber() == null) {
                    yield Check.problem("brak houseCardNumber (numer karty obsługi = housecard.id)");
                }
                if (place(model, c.name()).isEmpty()) {
                    yield Check.problem("nowy model nie zna miejsca „" + c.name() + "” - najpierw kemping albo region");
                }
                yield model.parties().findOneBy(RegisteredIdentifier.houseCardNumber(c.houseCardNumber())).isPresent()
                        ? Check.known("karta obsługi o tym numerze już jest") : Check.go();
            }
            default -> Check.problem("nieznane polecenie");
        };
    }

    private Check campsite(PartyConfiguration model, String name, String region) {
        if (named(model, name, Role.REGION).isPresent()) {
            return Check.problem("nazwa jest już regionem w nowym modelu");
        }
        Optional<Party> campsite = named(model, name, Role.ACCEPTOR);
        if (campsite.isEmpty()) {
            return Check.go();
        }
        List<PartyRelationship> membership = model.relationships().from(campsite.get().id(),
                RelationshipName.REGION_MEMBERSHIP);
        Optional<String> nowIn = membership.stream().map(m -> nameOf(model, m.to())).findFirst();
        if (Objects.equals(nowIn.orElse(null), region)) {
            return Check.known("kemping już jest" + (region == null ? "" : " w tym regionie"));
        }
        return Check.problem("kemping już jest w nowym modelu " + nowIn.map(r -> "w regionie „" + r + "”")
                .orElse("poza regionem") + "; świat nie ma polecenia przeniesienia kempingu");
    }

    /**
     * The party of the name playing the role; a name meaning two such parties is a problem, not a guess.
     */
    static Optional<Party> named(PartyConfiguration model, String name, Role role) {
        List<Party> found = model.parties().all().stream()
                .filter(party -> party.name().equals(name) && party.plays(role)).toList();
        if (found.size() > 1) {
            throw new IllegalStateException("nazwa „" + name + "” oznacza w nowym modelu " + found.size()
                    + " podmioty z rolą " + role.name());
        }
        return found.stream().findFirst();
    }

    static String nameOf(PartyConfiguration model, PartyId id) {
        return model.parties().findBy(id).map(Party::name).orElse(id.value().toString());
    }

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("brak pola " + field);
        }
    }

    private static Set<String> namesIn(TransferCommand c) {
        Set<String> names = new LinkedHashSet<>();
        Consumer<String> add = value -> {
            if (value != null && !value.isBlank()) {
                names.add(value);
            }
        };
        add.accept(c.name());
        add.accept(c.region());
        add.accept(c.campsite());
        add.accept(c.organization());
        add.accept(c.issuer());
        if (c.uid() != null && !c.op().equals("cardWithoutHolder")) {
            names.add("Guest " + c.uid());
        }
        if ("staffCard".equals(c.op()) && c.houseCardNumber() != null) {
            names.add("Staff #" + c.houseCardNumber());
        }
        if ("networkCard".equals(c.op()) || "issuerWithinTheNetwork".equals(c.op())) {
            names.add(PartyConfiguration.NETWORK_NAME);
        }
        return names;
    }
}
