package io.pillopl.acceptance;

import io.pillopl.acceptance.AcceptanceLever.Model;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Compares the answers of both models to the same question of {@link CardAcceptance} and keeps what differs:
 * <ul>
 *     <li>agreed — only counted;</li>
 *     <li>different — counted and appended to {@code acceptance-differences-<day>.jsonl};</li>
 *     <li>unknown (the new model was never told about the card or the pedestal) — not a difference: counted apart
 *     and appended to {@code acceptance-unknown-<day>.jsonl}.</li>
 * </ul>
 * Answers are compared as the port sees them: sets regardless of order, a failure of one side against an answer of
 * the other is a difference. Reaction to a difference: the line in the file (no alert, no automatic move of the
 * lever). Writing never fails the question: a line that cannot be written is logged.
 */
public class AcceptanceReconciliation {

    public static final String DIFFERENCES = "differences";

    public static final String UNKNOWN = "unknown";

    private static final Logger LOG = LoggerFactory.getLogger(AcceptanceReconciliation.class);

    private final ReconciliationLog log;

    private final Clock clock;

    private final AtomicLong agreed = new AtomicLong();

    private final AtomicLong different = new AtomicLong();

    private final AtomicLong unknown = new AtomicLong();

    public AcceptanceReconciliation(ReconciliationLog log, Clock clock) {
        this.log = log;
        this.clock = clock;
    }

    /**
     * Both models were asked; counts the pair as agreed or writes the difference.
     */
    public void compare(Question question, Model answering, Outcome legacy, Outcome party) {
        Optional<String> difference = difference(legacy, party);
        if (difference.isEmpty()) {
            agreed.incrementAndGet();
            return;
        }
        different.incrementAndGet();
        Map<String, Object> entry = entry(question, answering);
        entry.put("legacy", legacy.shown());
        entry.put("party", party.shown());
        entry.put("diff", difference.get());
        write(DIFFERENCES, entry);
    }

    /**
     * The new model does not know the card or the pedestal of the question; the old model answered.
     */
    public void unknownToNewModel(Question question, Model answering, String reason) {
        unknown.incrementAndGet();
        Map<String, Object> entry = entry(question, answering);
        entry.put("party", UNKNOWN);
        entry.put("reason", reason);
        write(UNKNOWN, entry);
    }

    public Summary summary() {
        return new Summary(agreed.get(), different.get(), unknown.get());
    }

    /**
     * @return the last lines of today's file of differences (or of unknowns), the newest last
     */
    public List<String> recent(String kind, int limit) {
        return log.lastLines(kind, limit);
    }

    /**
     * @return what differs between the two answers, empty when the port cannot tell them apart
     */
    static Optional<String> difference(Outcome legacy, Outcome party) {
        if (legacy.failure() != null || party.failure() != null) {
            if (Objects.equals(legacy.failure(), party.failure())) {
                return Optional.empty();
            }
            return Optional.of(describe(legacy) + " → " + describe(party));
        }
        if (Objects.equals(legacy.answer(), party.answer())) {
            return Optional.empty();
        }
        if (legacy.answer() instanceof Collection<?> old && party.answer() instanceof Collection<?> fresh) {
            return Optional.of("only in legacy: " + texts(minus(old, fresh)) + ", only in party: "
                    + texts(minus(fresh, old)));
        }
        return Optional.of(describe(legacy) + " → " + describe(party));
    }

    private static Collection<?> minus(Collection<?> from, Collection<?> other) {
        return from.stream().filter(element -> !other.contains(element)).toList();
    }

    private static String describe(Outcome outcome) {
        return outcome.failure() != null ? outcome.failure() : String.valueOf(outcome.shown());
    }

    private static TreeSet<String> texts(Collection<?> values) {
        TreeSet<String> texts = new TreeSet<>();
        values.forEach(value -> texts.add(String.valueOf(value)));
        return texts;
    }

    private Map<String, Object> entry(Question question, Model answering) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("at", clock.instant().toString());
        entry.put("question", question.name());
        entry.put("input", question.input());
        entry.put("answering", answering.value());
        return entry;
    }

    private void write(String kind, Map<String, Object> entry) {
        try {
            log.append(kind, entry);
        } catch (RuntimeException e) {
            LOG.error("Reconciliation line not written: {}", entry, e);
        }
    }

    /**
     * A question of the port in its own words: the method and its parameters as text.
     */
    public record Question(String name, Map<String, String> input) {
    }

    /**
     * What one model said: an answer, or the failure it ended with ({@code ExceptionType: message}).
     */
    public record Outcome(Object answer, String failure) {

        public static Outcome answered(Object answer) {
            return new Outcome(answer, null);
        }

        public static Outcome failed(RuntimeException exception) {
            return new Outcome(null, exception.getClass().getSimpleName() + ": " + exception.getMessage());
        }

        /**
         * @return the answer as written to the file: a set as a sorted list of texts, a failure as its text
         */
        Object shown() {
            if (failure != null) {
                return Map.of("failure", failure);
            }
            if (answer instanceof Collection<?> values) {
                return List.copyOf(texts(values));
            }
            return answer;
        }
    }

    /**
     * Counters since the start of the application.
     */
    public record Summary(long agreed, long different, long unknown) {
    }
}
