package io.pillopl.party;

import java.util.function.Function;

/**
 * An answer of the model: either it knows the answer, or it says it does not know the card or the pedestal
 * (they were never given to the model) — which is not the same as "no".
 */
public sealed interface Answer<T> {

    record Known<T>(T value) implements Answer<T> {
    }

    record NotKnown<T>(String what) implements Answer<T> {
    }

    static <T> Answer<T> known(T value) {
        return new Known<>(value);
    }

    static <T> Answer<T> notKnown(String what) {
        return new NotKnown<>(what);
    }

    default <R> Answer<R> map(Function<T, R> mapping) {
        return switch (this) {
            case Known<T> known -> new Known<>(mapping.apply(known.value()));
            case NotKnown<T> notKnown -> new NotKnown<>(notKnown.what());
        };
    }
}
