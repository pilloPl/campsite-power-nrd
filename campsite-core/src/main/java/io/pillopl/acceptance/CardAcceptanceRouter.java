package io.pillopl.acceptance;

import io.pillopl.acceptance.AcceptanceLever.Model;
import io.pillopl.acceptance.AcceptanceLever.Position;
import io.pillopl.acceptance.AcceptanceReconciliation.Outcome;
import io.pillopl.acceptance.AcceptanceReconciliation.Question;
import io.pillopl.acceptance.PartyCardAcceptance.NotKnownToNewModel;
import io.pillopl.value.CardRfid;
import io.pillopl.value.HouseCardId;
import io.pillopl.value.PedestalCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * {@link CardAcceptance} answered by the model the lever points at, switched while the application runs.
 * <ul>
 *     <li>The answering model's answer goes to the caller; its failures pass unchanged — except that the new model
 *     saying it does not know the card or the pedestal ({@link NotKnownToNewModel}) is answered by the old model and
 *     counted as unknown.</li>
 *     <li>With comparing on, the other model is asked too and both answers go to {@link AcceptanceReconciliation};
 *     a failure of the model that does not answer never reaches the caller.</li>
 *     <li>Questions only: commands keep going to the old model, so the new model's world grows stale after the seed.</li>
 * </ul>
 * Every move of the lever is logged.
 */
public class CardAcceptanceRouter implements CardAcceptance {

    private static final Logger LOG = LoggerFactory.getLogger(CardAcceptanceRouter.class);

    private final CardAcceptance legacy;

    private final CardAcceptance party;

    private final AcceptanceLever lever;

    private final AcceptanceReconciliation reconciliation;

    private final AtomicReference<Position> lastPosition = new AtomicReference<>();

    public CardAcceptanceRouter(CardAcceptance legacy, CardAcceptance party, AcceptanceLever lever,
                                AcceptanceReconciliation reconciliation) {
        this.legacy = legacy;
        this.party = party;
        this.lever = lever;
        this.reconciliation = reconciliation;
    }

    @Override
    public boolean isCardAcceptedAt(CardRfid card, PedestalCode pedestal) {
        return ask(new Question("isCardAcceptedAt", Map.of("card", card.value(), "pedestal", pedestal.value())),
                model -> model.isCardAcceptedAt(card, pedestal));
    }

    @Override
    public Set<IssuerName> issuersAcceptedAt(PedestalCode pedestal) {
        return ask(new Question("issuersAcceptedAt", Map.of("pedestal", pedestal.value())),
                model -> model.issuersAcceptedAt(pedestal));
    }

    @Override
    public Set<HouseCardId> staffCardsAt(PedestalCode pedestal) {
        return ask(new Question("staffCardsAt", Map.of("pedestal", pedestal.value())),
                model -> model.staffCardsAt(pedestal));
    }

    @Override
    public boolean isNetworkCard(CardRfid card) {
        return ask(new Question("isNetworkCard", Map.of("card", card.value())), model -> model.isNetworkCard(card));
    }

    private <T> T ask(Question question, Function<CardAcceptance, T> asked) {
        Position position = lever.position();
        noteMove(position);
        return position.answering() == Model.PARTY
                ? askPartyFirst(question, asked, position)
                : askLegacyFirst(question, asked, position);
    }

    private <T> T askLegacyFirst(Question question, Function<CardAcceptance, T> asked, Position position) {
        T answer = asked.apply(legacy);
        if (position.comparing()) {
            try {
                reconciliation.compare(question, Model.LEGACY, Outcome.answered(answer), Outcome.answered(asked.apply(party)));
            } catch (NotKnownToNewModel e) {
                reconciliation.unknownToNewModel(question, Model.LEGACY, e.getMessage());
            } catch (RuntimeException e) {
                reconciliation.compare(question, Model.LEGACY, Outcome.answered(answer), Outcome.failed(e));
            }
        }
        return answer;
    }

    private <T> T askPartyFirst(Question question, Function<CardAcceptance, T> asked, Position position) {
        T answer;
        try {
            answer = asked.apply(party);
        } catch (NotKnownToNewModel e) {
            reconciliation.unknownToNewModel(question, Model.PARTY, e.getMessage());
            return asked.apply(legacy);
        }
        if (position.comparing()) {
            Outcome fromLegacy;
            try {
                fromLegacy = Outcome.answered(asked.apply(legacy));
            } catch (RuntimeException e) {
                fromLegacy = Outcome.failed(e);
            }
            reconciliation.compare(question, Model.PARTY, fromLegacy, Outcome.answered(answer));
        }
        return answer;
    }

    private void noteMove(Position position) {
        Position before = lastPosition.getAndSet(position);
        if (!position.equals(before)) {
            LOG.info("Card acceptance lever: {} → {}", before == null ? "start" : before, position);
        }
    }
}
