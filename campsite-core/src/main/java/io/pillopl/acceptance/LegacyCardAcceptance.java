package io.pillopl.acceptance;

import io.pillopl.card.CampingCard;
import io.pillopl.card.HouseCard;
import io.pillopl.card.HouseCardService;
import io.pillopl.group.Group;
import io.pillopl.group.GroupService;
import io.pillopl.infrastructure.Pedestal;
import io.pillopl.persistence.dao.CampingCardDao;
import io.pillopl.persistence.dao.PedestalDao;
import io.pillopl.value.CardRfid;
import io.pillopl.value.HouseCardId;
import io.pillopl.value.PedestalCode;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The port answered by the old model: the same calls the callers make today.
 * <ul>
 *     <li>{@link #isCardAcceptedAt} — {@code ValidationService.isCardAcceptedAt}: the in-memory agreement walk of
 *     the guest's issuer group, then the pedestal against the accepting groups;</li>
 *     <li>{@link #issuersAcceptedAt} — {@code LocalCardListService.buildLocalCardList}: the recursive SQL over the
 *     pedestal's group, issuer group ids translated to issuer names;</li>
 *     <li>{@link #staffCardsAt} — {@code HouseCardService.getHouseCardsForPedestal}: active house cards of the
 *     pedestal's group and its ancestors;</li>
 *     <li>{@link #isNetworkCard} — {@code IssuerCardImportService.isNetworkCard}: guest group in the subtree of the
 *     network card group (the same public calls, the method itself is package-private).</li>
 * </ul>
 */
public class LegacyCardAcceptance implements CardAcceptance {

    private final GroupService groupService;

    private final PedestalDao pedestalDao;

    private final CampingCardDao campingCardDao;

    private final HouseCardService houseCardService;

    public LegacyCardAcceptance(GroupService groupService, PedestalDao pedestalDao, CampingCardDao campingCardDao,
                                HouseCardService houseCardService) {
        this.groupService = groupService;
        this.pedestalDao = pedestalDao;
        this.campingCardDao = campingCardDao;
        this.houseCardService = houseCardService;
    }

    @Override
    public boolean isCardAcceptedAt(CardRfid card, PedestalCode pedestal) {
        Pedestal found = pedestalDao.findByCode(pedestal.value());
        if (found == null || found.isDeleted()) {
            return false;
        }
        CampingCard campingCard = campingCardDao.findByCardRfid(card.value());
        return groupService.isCardAcceptedAt(found.getId(), campingCard);
    }

    @Override
    public Set<IssuerName> issuersAcceptedAt(PedestalCode pedestal) {
        Pedestal found = pedestalDao.findByCode(pedestal.value());
        Set<IssuerName> issuers = new LinkedHashSet<>();
        if (found == null || found.isDeleted()) {
            return issuers;
        }
        for (Long issuerGroupId : groupService.findIssuerGroupIdsAcceptedAt(found.getGroup())) {
            issuers.add(IssuerName.of(groupService.fetchByGroupId(issuerGroupId).getName()));
        }
        return issuers;
    }

    @Override
    public Set<HouseCardId> staffCardsAt(PedestalCode pedestal) {
        Set<HouseCardId> staffCards = new LinkedHashSet<>();
        for (HouseCard houseCard : houseCardService.getHouseCardsForPedestal(pedestal.value())) {
            staffCards.add(HouseCardId.of(houseCard.getId()));
        }
        return staffCards;
    }

    @Override
    public boolean isNetworkCard(CardRfid card) {
        CampingCard campingCard = campingCardDao.findByCardRfid(card.value());
        if (campingCard == null || campingCard.getGuest() == null || campingCard.getGuest().getGroup() == null) {
            return false;
        }
        Group networkCardGroup = groupService.fetchNetworkCardIssuerGroup();
        List<Long> networkGroupIds = networkCardGroup != null ? groupService.findManageable(networkCardGroup) : null;
        return networkGroupIds != null && networkGroupIds.contains(campingCard.getGuest().getGroup().getId());
    }
}
