package io.pillopl.seeder;

import io.pillopl.acceptance.world.LegacyAcceptanceWorld;
import io.pillopl.acceptance.world.PartyAcceptanceWorld;
import io.pillopl.card.HouseCard;
import io.pillopl.group.GroupManager;
import io.pillopl.group.GroupService;
import io.pillopl.group.attribute.LocalListAttribute;
import io.pillopl.infrastructure.Pedestal;
import io.pillopl.infrastructure.Socket;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.persistence.dao.CampingCardDao;
import io.pillopl.persistence.dao.GuestDao;
import io.pillopl.persistence.dao.HouseCardDao;
import io.pillopl.persistence.dao.LocalListAttributeDao;
import io.pillopl.persistence.dao.LocationDao;
import io.pillopl.persistence.dao.PedestalDao;
import io.pillopl.persistence.dao.PedestalTypeDao;
import io.pillopl.persistence.dao.SocketTypeDao;
import io.pillopl.value.HouseCardId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Local run only (profile {@code acceptance-seed}): puts {@link AcceptanceSeed} into both models at start-up.
 * The old model once (the region of the seed is the marker), in one transaction, through {@link LegacyAcceptanceWorld};
 * then, for the comparison on the console, one socket per seeded pedestal and a local list allowed on the seeded
 * campsites (old model only, outside the world). The Party model on every start (it lives in memory), through
 * {@link PartyAcceptanceWorld}, with the staff card numbers of the old model. Runs after the demo seeder and before
 * the Quartz scheduler.
 */
@Component
@Profile("acceptance-seed")
public class AcceptanceSeeder implements SmartLifecycle {

    /**
     * After the demo seeder (phase 0), before the Quartz scheduler.
     */
    static final int PHASE = 1;

    static final String SOCKET_TYPE = "CEE blue 16A";

    private static final Logger LOG = LoggerFactory.getLogger(AcceptanceSeeder.class);

    private final PartyConfiguration partyConfiguration;
    private final GroupService groupService;
    private final GroupManager groupManager;
    private final GuestDao guestDao;
    private final CampingCardDao campingCardDao;
    private final HouseCardDao houseCardDao;
    private final PedestalDao pedestalDao;
    private final PedestalTypeDao pedestalTypeDao;
    private final LocationDao locationDao;
    private final SocketTypeDao socketTypeDao;
    private final LocalListAttributeDao localListAttributeDao;
    private final TransactionTemplate transactionTemplate;

    private volatile boolean running;

    public AcceptanceSeeder(PartyConfiguration partyConfiguration, GroupService groupService,
                            GroupManager groupManager, GuestDao guestDao, CampingCardDao campingCardDao,
                            HouseCardDao houseCardDao, PedestalDao pedestalDao, PedestalTypeDao pedestalTypeDao,
                            LocationDao locationDao, SocketTypeDao socketTypeDao,
                            LocalListAttributeDao localListAttributeDao,
                            PlatformTransactionManager transactionManager) {
        this.partyConfiguration = partyConfiguration;
        this.groupService = groupService;
        this.groupManager = groupManager;
        this.guestDao = guestDao;
        this.campingCardDao = campingCardDao;
        this.houseCardDao = houseCardDao;
        this.pedestalDao = pedestalDao;
        this.pedestalTypeDao = pedestalTypeDao;
        this.locationDao = locationDao;
        this.socketTypeDao = socketTypeDao;
        this.localListAttributeDao = localListAttributeDao;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public void start() {
        running = true;
        List<HouseCardId> staffCards = transactionTemplate.execute(status -> seedOldModelOnce());
        seedPartyModel(staffCards);
    }

    @Override
    public void stop() {
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return PHASE;
    }

    private List<HouseCardId> seedOldModelOnce() {
        if (groupService.fetchSiteGroup(AcceptanceSeed.REGION) != null) {
            LOG.info("Acceptance seed: old model seeded already, kept");
            return staffCardsOfOldModel();
        }
        List<HouseCardId> staffCards = AcceptanceSeed.into(new LegacyAcceptanceWorld(groupService, groupManager,
                guestDao, campingCardDao, houseCardDao, pedestalDao, pedestalTypeDao, locationDao));
        for (String code : AcceptanceSeed.PEDESTALS) {
            Pedestal pedestal = pedestalDao.findByCode(code);
            Socket socket = new Socket(code + "_1", socketTypeDao.findByName(SOCKET_TYPE), 1);
            pedestal.addSocket(socket);
            pedestalDao.saveAndFlush(pedestal);
        }
        for (String campsite : AcceptanceSeed.CAMPSITES) {
            LocalListAttribute localList = new LocalListAttribute(true, true, true);
            localList.setGroup(groupService.fetchSiteGroup(campsite));
            localListAttributeDao.saveAndFlush(localList);
        }
        LOG.info("Acceptance seed: old model seeded, staff cards {}", staffCards);
        return staffCards;
    }

    private List<HouseCardId> staffCardsOfOldModel() {
        List<HouseCardId> staffCards = new ArrayList<>();
        for (String uid : AcceptanceSeed.STAFF_CARDS) {
            List<HouseCard> found = houseCardDao.findActiveByRfidAndNumber(uid, null);
            if (found.size() != 1) {
                throw new SeedsDoNotMatch("staff card " + uid + " found " + found.size() + " times in the old model");
            }
            staffCards.add(HouseCardId.of(found.get(0).getId()));
        }
        return staffCards;
    }

    /**
     * The Party model numbers staff cards one after another from a given number; the old model's ids must follow
     * each other too, otherwise both models would name different staff cards.
     */
    private void seedPartyModel(List<HouseCardId> staffCardsOfOldModel) {
        long first = staffCardsOfOldModel.get(0).value();
        List<HouseCardId> staffCards = AcceptanceSeed.into(new PartyAcceptanceWorld(partyConfiguration, first));
        if (!staffCards.equals(staffCardsOfOldModel)) {
            throw new SeedsDoNotMatch("staff cards " + staffCards + " in the Party model, " + staffCardsOfOldModel
                    + " in the old model");
        }
        LOG.info("Acceptance seed: Party model seeded, staff cards {}", staffCards);
    }

    /**
     * The two models would not describe the same situation.
     */
    public static class SeedsDoNotMatch extends RuntimeException {

        SeedsDoNotMatch(String message) {
            super("Acceptance seed: " + message);
        }
    }
}
