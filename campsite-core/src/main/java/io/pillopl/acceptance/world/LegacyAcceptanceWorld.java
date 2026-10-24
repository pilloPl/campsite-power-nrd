package io.pillopl.acceptance.world;

import io.pillopl.card.CampingCard;
import io.pillopl.card.HouseCard;
import io.pillopl.card.HouseCardType;
import io.pillopl.group.Group;
import io.pillopl.group.GroupManager;
import io.pillopl.group.GroupService;
import io.pillopl.guest.Guest;
import io.pillopl.guest.GuestType;
import io.pillopl.infrastructure.Location;
import io.pillopl.infrastructure.Pedestal;
import io.pillopl.infrastructure.PedestalLinkVersion;
import io.pillopl.infrastructure.PedestalType;
import io.pillopl.persistence.dao.CampingCardDao;
import io.pillopl.persistence.dao.GuestDao;
import io.pillopl.persistence.dao.HouseCardDao;
import io.pillopl.persistence.dao.LocationDao;
import io.pillopl.persistence.dao.PedestalDao;
import io.pillopl.persistence.dao.PedestalTypeDao;
import io.pillopl.value.HouseCardId;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/**
 * The world in the old model: everything is a group of the HR market. Regions and campsites are SITE groups under
 * {@code HR SITES}, issuers ISSUER groups under {@code HR ISSUERS}, units child groups, agreements the associated
 * SITE groups of the issuer group, the network's own cards guests in the {@code NETWORK CARD} subtree, staff cards
 * house cards hanging on a SITE group.
 * <p>
 * Groups and agreements go through the production {@link GroupManager}; guests, cards, house cards and pedestals
 * have no production path without a console user and an owner, so they are saved through the DAOs (the same lines
 * as the test fixtures). Runs in the caller's transaction (tests: the scenario's transaction; seeder: its own).
 */
public class LegacyAcceptanceWorld implements AcceptanceWorld {

    static final String MARKET_SITES = "HR SITES";
    static final String MARKET_ISSUERS = "HR ISSUERS";
    static final String PEDESTAL_MANUFACTURER = "ACME PEDESTALS";
    static final String PEDESTAL_TYPE = "P4";
    static final String BILLING_ACCOUNT_NO = "400012345678";

    private final GroupService groupService;
    private final GroupManager groupManager;
    private final GuestDao guestDao;
    private final CampingCardDao campingCardDao;
    private final HouseCardDao houseCardDao;
    private final PedestalDao pedestalDao;
    private final PedestalTypeDao pedestalTypeDao;
    private final LocationDao locationDao;

    private final Map<String, Long> places = new HashMap<>();
    private final Map<String, Long> issuers = new HashMap<>();

    public LegacyAcceptanceWorld(GroupService groupService, GroupManager groupManager, GuestDao guestDao,
                                 CampingCardDao campingCardDao, HouseCardDao houseCardDao, PedestalDao pedestalDao,
                                 PedestalTypeDao pedestalTypeDao, LocationDao locationDao) {
        this.groupService = groupService;
        this.groupManager = groupManager;
        this.guestDao = guestDao;
        this.campingCardDao = campingCardDao;
        this.houseCardDao = houseCardDao;
        this.pedestalDao = pedestalDao;
        this.pedestalTypeDao = pedestalTypeDao;
        this.locationDao = locationDao;
    }

    @Override
    public void region(String name) {
        places.put(name, groupManager.createChildGroup(groupService.fetchSiteGroup(MARKET_SITES), name, name).getId());
    }

    @Override
    public void campsite(String name) {
        places.put(name, groupManager.createChildGroup(groupService.fetchSiteGroup(MARKET_SITES), name, name).getId());
    }

    @Override
    public void campsiteIn(String name, String region) {
        places.put(name, groupManager.createChildGroup(placeGroup(region), name, name).getId());
    }

    @Override
    public void pedestal(String code, String campsite) {
        Pedestal pedestal = new Pedestal(code, pedestalType(), location(campsite));
        pedestal.setGroup(placeGroup(campsite));
        pedestalDao.saveAndFlush(pedestal);
    }

    @Override
    public void issuer(String name) {
        issuers.put(name, groupManager.createChildGroup(groupService.fetchIssuerGroup(MARKET_ISSUERS), name, name)
                .getId());
    }

    @Override
    public void issuerWithin(String name, String organization) {
        issuers.put(name, groupManager.createChildGroup(issuerGroup(organization), name, name).getId());
    }

    @Override
    public void issuerWithinTheNetwork(String name) {
        issuers.put(name, groupManager.createChildGroup(groupService.fetchNetworkCardIssuerGroup(), name, name)
                .getId());
    }

    @Override
    public void agreementWithCampsite(String issuer, String campsite) {
        groupManager.addAcceptanceAgreement(issuerGroup(issuer), placeGroup(campsite));
    }

    @Override
    public void agreementWithRegion(String issuer, String region) {
        groupManager.addAcceptanceAgreement(issuerGroup(issuer), placeGroup(region));
    }

    @Override
    public void guestCard(String uid, String issuer) {
        card(uid, guestOf(issuerGroup(issuer), uid));
    }

    @Override
    public void networkCard(String uid) {
        card(uid, guestOf(groupService.fetchNetworkCardIssuerGroup(), uid));
    }

    @Override
    public void cardWithoutHolder(String uid) {
        card(uid, null);
    }

    @Override
    public HouseCardId staffCardAtCampsite(String uid, String campsite) {
        return houseCard(uid, placeGroup(campsite));
    }

    @Override
    public HouseCardId staffCardInRegion(String uid, String region) {
        return houseCard(uid, placeGroup(region));
    }

    @Override
    public void staffCardSwitchedOff(HouseCardId staffCard) {
        HouseCard houseCard = houseCardDao.findById(staffCard.value()).orElseThrow();
        houseCard.setActive(false);
        houseCardDao.saveAndFlush(houseCard);
    }

    private Group placeGroup(String name) {
        return groupService.fetchByGroupId(known(places, name, "place"));
    }

    private Group issuerGroup(String name) {
        return groupService.fetchByGroupId(known(issuers, name, "issuer"));
    }

    private static Long known(Map<String, Long> ids, String name, String what) {
        Long id = ids.get(name);
        if (id == null) {
            throw new UnknownInWorld(what, name);
        }
        return id;
    }

    private Guest guestOf(Group issuerGroup, String uid) {
        return guestDao.saveAndFlush(new Guest(issuerGroup, GuestType.TRANSIT, "Guest " + uid));
    }

    private void card(String uid, Guest guest) {
        campingCardDao.saveAndFlush(new CampingCard.Builder(uid, "N" + uid)
                .guest(guest)
                .validFrom(LocalDate.now().minusDays(2))
                .validTo(LocalDate.now().plusDays(5))
                .billingAccountNo(BILLING_ACCOUNT_NO)
                .build());
    }

    private HouseCardId houseCard(String uid, Group group) {
        HouseCard houseCard = new HouseCard(HouseCardType.STAFF, uid, "H" + uid);
        houseCard.setGroup(group);
        return HouseCardId.of(houseCardDao.saveAndFlush(houseCard).getId());
    }

    private PedestalType pedestalType() {
        PedestalType type = pedestalTypeDao.findByManufacturerAndName(PEDESTAL_MANUFACTURER, PEDESTAL_TYPE);
        if (type == null) {
            type = new PedestalType(PEDESTAL_MANUFACTURER, PEDESTAL_TYPE, PedestalLinkVersion.V1);
            type.setLocalCardList(true);
            type.setLocalCardListCapacity(250);
            type.setMaxSockets(4);
            type = pedestalTypeDao.saveAndFlush(type);
        }
        return type;
    }

    private Location location(String campsite) {
        Location location = new Location("Rovinj", "52210", "Obala", "12");
        location.setName(campsite);
        location.setCountryIso("HR");
        return locationDao.saveAndFlush(location);
    }

    /**
     * A command refers to a place or an issuer the world was not told about.
     */
    public static class UnknownInWorld extends RuntimeException {

        UnknownInWorld(String what, String name) {
            super("Unknown " + what + " in the world: " + name);
        }
    }
}
