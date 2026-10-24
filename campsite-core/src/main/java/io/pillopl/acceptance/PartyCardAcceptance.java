package io.pillopl.acceptance;

import io.pillopl.party.AcceptancePermissions;
import io.pillopl.party.Answer;
import io.pillopl.value.CardRfid;
import io.pillopl.value.HouseCardId;
import io.pillopl.value.PedestalCode;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * {@link CardAcceptance} answered by the Party model (campsite-party). When the model does not know the card or
 * the pedestal, it says so with {@link NotKnownToNewModel} — never a "no".
 */
public class PartyCardAcceptance implements CardAcceptance {

    private final AcceptancePermissions permissions;

    public PartyCardAcceptance(AcceptancePermissions permissions) {
        this.permissions = permissions;
    }

    @Override
    public boolean isCardAcceptedAt(CardRfid card, PedestalCode pedestal) {
        return valueOf(permissions.isCardAcceptedAt(card.value(), pedestal.value()));
    }

    @Override
    public Set<IssuerName> issuersAcceptedAt(PedestalCode pedestal) {
        return valueOf(permissions.issuersAcceptedAt(pedestal.value())).stream()
                .map(IssuerName::of)
                .collect(Collectors.toSet());
    }

    @Override
    public Set<HouseCardId> staffCardsAt(PedestalCode pedestal) {
        return valueOf(permissions.houseCardNumbersAt(pedestal.value())).stream()
                .map(HouseCardId::new)
                .collect(Collectors.toSet());
    }

    @Override
    public boolean isNetworkCard(CardRfid card) {
        return valueOf(permissions.isNetworkCard(card.value()));
    }

    private static <T> T valueOf(Answer<T> answer) {
        return switch (answer) {
            case Answer.Known<T> known -> known.value();
            case Answer.NotKnown<T> notKnown -> throw new NotKnownToNewModel(notKnown.what());
        };
    }

    /**
     * The new model was never told about the card or the pedestal (outside the seed), so it cannot answer.
     * Not the same as "no": whoever asks can turn to the old model.
     */
    public static class NotKnownToNewModel extends RuntimeException {

        NotKnownToNewModel(String what) {
            super("The Party model does not know " + what);
        }
    }
}
