package io.pillopl.party;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Where a pedestal stands: a projection of the pedestal code on the campsite. Pedestals themselves are not parties
 * and stay outside the model.
 */
public class Pedestals {

    private final Map<String, PartyId> campsiteOfPedestal = new ConcurrentHashMap<>();

    public void standsAt(String pedestalCode, PartyId campsite) {
        campsiteOfPedestal.put(pedestalCode, campsite);
    }

    public Optional<PartyId> campsiteOf(String pedestalCode) {
        return Optional.ofNullable(campsiteOfPedestal.get(pedestalCode));
    }

    /**
     * The codes of the pedestals standing at the campsite.
     */
    public Set<String> at(PartyId campsite) {
        return campsiteOfPedestal.entrySet().stream()
                .filter(entry -> entry.getValue().equals(campsite))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    public int count() {
        return campsiteOfPedestal.size();
    }

    Pedestals copy() {
        Pedestals copy = new Pedestals();
        copy.campsiteOfPedestal.putAll(campsiteOfPedestal);
        return copy;
    }
}
