package io.pillopl.assistant;

import io.pillopl.acceptance.CardAcceptance;
import io.pillopl.acceptance.IssuerName;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.party.Role;
import io.pillopl.value.CardRfid;
import io.pillopl.value.HouseCardId;
import io.pillopl.value.PedestalCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Preview and apply of a transfer on the in-memory Party model, legacy answering as a fixed stub.
 */
class TransfersTest {

    private final PartyConfiguration live = PartyConfiguration.inMemory();
    private Transfers transfers;
    private PartyView view;

    @BeforeEach
    void setUp() {
        AcceptancePlaces places = new AcceptancePlaces(new LegacyThatAcceptsCard9OnPedestalP1(),
                TransactionOperations.withoutTransaction());
        transfers = new Transfers(live, new PartyMigration(), places, new MigrationKnowledge());
        view = new PartyView(live);
    }

    @Test
    void previewShowsTheEffectOnTheCopyAndLeavesTheLiveModelAlone() {
        Transfers.Preview preview = transfers.preview(normalCase());

        assertThat(preview.ready()).isTrue();
        assertThat(preview.outcome().applied()).hasSize(6);
        assertThat(answer(preview, "M1 karta 9 na słupku P1")).containsEntry("legacy", true)
                .containsEntry("przed", "NIE ZNAM").containsEntry("po", "ZGODNE");
        assertThat(answer(preview, "M4 czy 9 to karta sieci")).containsEntry("po", "ZGODNE");
        assertThat(view.search("KAMP LAZISE", null, 10)).isEmpty();
    }

    @Test
    void applyRunsTheCommandsOnTheLiveModel() {
        PartyMigration.Outcome outcome = transfers.apply(normalCase().commands());

        assertThat(outcome.applied()).hasSize(6);
        assertThat(live.acceptancePermissions().isCardAcceptedAt("9", "P1"))
                .isEqualTo(io.pillopl.party.Answer.known(true));
        assertThat(view.cards("KAMP LAZISE")).singleElement()
                .satisfies(card -> assertThat((List<?>) card.get("relacje")).hasSize(2))
                .satisfies(card -> assertThat(card.get("slupki")).isEqualTo(List.of("P1")));
    }

    @Test
    void theSamePlanAppliedAgainOnlySkips() {
        transfers.apply(normalCase().commands());

        Transfers.Preview again = transfers.preview(normalCase());

        assertThat(again.ready()).isFalse();
        assertThat(again.outcome().skipped()).hasSize(6);
        assertThat(again.shown()).containsKey("uwaga");
    }

    @Test
    void refusesACommandWithoutAnAcceptedDecision() {
        Transfers.Plan plan = new Transfers.Plan("umowa z sekcją", null, List.of(
                new TransferCommand("region", "IT SARDEGNA", null, null, null, null, null, null, null, "D99", "tbl_group 1"),
                new TransferCommand("region", "IT VENETO", null, null, null, null, null, null, null, "D08", "tbl_group 2"),
                new TransferCommand("region", "IT LAZIO", null, null, null, null, null, null, null, "D02", null)),
                List.of(), List.of());

        Transfers.Preview preview = transfers.preview(plan);

        assertThat(preview.ready()).isFalse();
        assertThat(preview.decisionProblems()).hasSize(3)
                .anySatisfy(p -> assertThat(p).contains("nie ma decyzji D99"))
                .anySatisfy(p -> assertThat(p).contains("D08 nie jest przyjętą decyzją"))
                .anySatisfy(p -> assertThat(p).contains("brak źródła"));
    }

    @Test
    void neverGivesASecondHolderToTheSameUid() {
        transfers.apply(normalCase().commands());
        Transfers.Plan secondHolder = new Transfers.Plan("ten sam UID", null, List.of(
                cmd("issuer", "IT OTHER CLUB", null, null, null, "D01"),
                new TransferCommand("guestCard", null, null, null, null, "IT OTHER CLUB", null, "9", null, "D03",
                        "camping_card 2")), List.of(), List.of());

        Transfers.Preview preview = transfers.preview(secondHolder);

        assertThat(preview.ready()).isFalse();
        assertThat(preview.outcome().problems()).singleElement().asString().contains("jednego posiadacza");
        assertThatThrownBy(() -> transfers.apply(secondHolder.commands())).isInstanceOf(AssistantRefused.class);
        assertThat(view.search("IT OTHER CLUB", null, 10)).isEmpty();
    }

    @Test
    void refusesToMoveACampsiteAlreadyInAnotherRegion() {
        transfers.apply(normalCase().commands());
        Transfers.Plan moved = new Transfers.Plan("przeniesienie", null, List.of(
                cmd("region", "IT VENETO", null, null, null, "D02"),
                new TransferCommand("campsiteIn", "KAMP LAZISE", "IT VENETO", null, null, null, null, null, null, "D02",
                        "tbl_group 600000244")), List.of(), List.of());

        Transfers.Preview preview = transfers.preview(moved);

        assertThat(preview.outcome().problems()).singleElement().asString().contains("w regionie „IT SARDEGNA”");
        assertThat(PartyMigration.named(live, "IT VENETO", Role.REGION)).isEmpty();
    }

    @Test
    void flattensTheTreeAndAssignsStaffCardsWithoutUid() {
        Transfers.Plan deepTree = new Transfers.Plan("kemping w kempingu", null, List.of(
                cmd("region", "HR SITES", null, null, null, "D06"),
                cmd("region", "HR ISTRIA", null, null, null, "D06"),
                new TransferCommand("memberOfRegion", "HR ISTRIA", "HR SITES", null, null, null, null, null, null, "D06", "tbl_group 2"),
                cmd("campsiteAndRegion", "CAMPING TROGIR 2", null, null, null, "D01"),
                new TransferCommand("memberOfRegion", "CAMPING TROGIR 2", "HR ISTRIA", null, null, null, null, null, null, "D06", "tbl_group 3"),
                cmd("campsite", "AUTOKAMP POREC 2", null, null, null, "D01"),
                new TransferCommand("memberOfRegion", "AUTOKAMP POREC 2", "CAMPING TROGIR 2", null, null, null, null, null, null, "D06", "tbl_group 4"),
                new TransferCommand("memberOfRegion", "AUTOKAMP POREC 2", "HR SITES", null, null, null, null, null, null, "D06", "tbl_group 4"),
                new TransferCommand("pedestal", null, null, "AUTOKAMP POREC 2", null, null, "P1", null, null, "D01", "pedestal 1"),
                new TransferCommand("pedestal", null, null, "CAMPING TROGIR 2", null, null, "P2", null, null, "D01", "pedestal 2"),
                new TransferCommand("staffCard", "HR SITES", null, null, null, null, null, null, 7L, "D12", "housecard 7")),
                List.of(), List.of());

        Transfers.Preview preview = transfers.preview(deepTree);
        transfers.apply(deepTree.commands());

        assertThat(preview.ready()).as(preview.shown().toString()).isTrue();
        assertThat(live.acceptancePermissions().houseCardNumbersAt("P1")).isEqualTo(io.pillopl.party.Answer.known(Set.of(7L)));
        assertThat(live.acceptancePermissions().houseCardNumbersAt("P2")).isEqualTo(io.pillopl.party.Answer.known(Set.of()));
        assertThat(view.cards("CAMPING TROGIR 2")).singleElement()
                .satisfies(card -> assertThat(card.get("role")).isEqualTo(List.of("ACCEPTOR", "REGION")));
        assertThat(view.search("7", null, 5)).singleElement().satisfies(p -> assertThat(p.get("nazwa")).isEqualTo("Staff #7"));
    }

    @Test
    void neverAddsARoleToAnExistingPlace() {
        transfers.apply(normalCase().commands());

        Transfers.Preview preview = transfers.preview(new Transfers.Plan("rola", null, List.of(
                cmd("campsiteAndRegion", "KAMP LAZISE", null, null, null, "D01")), List.of(), List.of()));

        assertThat(preview.outcome().problems()).singleElement().asString().contains("nie dodaje roli");
    }

    private static Transfers.Plan normalCase() {
        return new Transfers.Plan("IT MOTORHOME FRIENDS na KAMP LAZISE", "D01–D05", List.of(
                cmd("region", "IT SARDEGNA", null, null, null, "D02"),
                new TransferCommand("campsiteIn", "KAMP LAZISE", "IT SARDEGNA", null, null, null, null, null, null, "D02",
                        "tbl_group 600000244"),
                new TransferCommand("pedestal", null, null, "KAMP LAZISE", null, null, "P1", null, null, "D03",
                        "pedestal 1"),
                cmd("issuer", "IT MOTORHOME FRIENDS", null, null, null, "D01"),
                new TransferCommand("agreementWithCampsite", null, null, "KAMP LAZISE", null, "IT MOTORHOME FRIENDS", null,
                        null, null, "D04", "group_associatedgroup 600000733-600000244"),
                new TransferCommand("guestCard", null, null, null, null, "IT MOTORHOME FRIENDS", null, "9", null, "D03",
                        "camping_card 1")), List.of(), List.of());
    }

    private static TransferCommand cmd(String op, String name, String region, String campsite, String issuer,
                                       String decision) {
        return new TransferCommand(op, name, region, campsite, null, issuer, null, null, null, decision, "tbl_group");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> answer(Transfers.Preview preview, String question) {
        return preview.answers().stream().filter(a -> a.get("pytanie").equals(question)).findFirst()
                .orElseThrow(() -> new AssertionError("no answer to " + question + " in " + preview.answers()));
    }

    private static class LegacyThatAcceptsCard9OnPedestalP1 implements CardAcceptance {

        @Override
        public boolean isCardAcceptedAt(CardRfid card, PedestalCode pedestal) {
            return card.value().equals("9") && pedestal.value().equals("P1");
        }

        @Override
        public Set<IssuerName> issuersAcceptedAt(PedestalCode pedestal) {
            return pedestal.value().equals("P1") ? Set.of(IssuerName.of("IT MOTORHOME FRIENDS")) : Set.of();
        }

        @Override
        public Set<HouseCardId> staffCardsAt(PedestalCode pedestal) {
            return Set.of();
        }

        @Override
        public boolean isNetworkCard(CardRfid card) {
            return false;
        }
    }
}
