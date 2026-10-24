package io.pillopl.party;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cards the network knows that nobody holds yet: an explicit state "not given", not a missing card.
 */
public class CardsWithoutHolder {

    private final Set<String> uids = ConcurrentHashMap.newKeySet();

    public void know(String cardUid) {
        uids.add(cardUid);
    }

    public boolean contains(String cardUid) {
        return uids.contains(cardUid);
    }

    public int count() {
        return uids.size();
    }

    CardsWithoutHolder copy() {
        CardsWithoutHolder copy = new CardsWithoutHolder();
        copy.uids.addAll(uids);
        return copy;
    }
}
