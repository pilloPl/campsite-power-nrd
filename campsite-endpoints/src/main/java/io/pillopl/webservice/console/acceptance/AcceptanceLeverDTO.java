package io.pillopl.webservice.console.acceptance;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * The card acceptance lever as the screen shows it.
 *
 * @param answering         the model answering the callers now: {@code legacy} | {@code party}
 * @param comparing         whether the other model is asked too and the answers compared
 * @param answerKey         the system property moving the answering model ({@code AcceptanceAnswer})
 * @param answerValue       its stored value, null when not set (then the start-up model answers)
 * @param compareKey        the system property switching the comparison ({@code AcceptanceCompare})
 * @param compareValue      its stored value, null when not set (then no comparison)
 * @param startUpModel      the model of the start-up switch {@code acceptance.model}
 * @param agreed            compared answers that agreed, since the start of the application
 * @param different         compared answers that differed, since the start
 * @param unknown           questions the new model did not know (the old model answered), since the start
 * @param reconciliationDirectory where the files {@code acceptance-differences|unknown-<yyyy-MM-dd>.jsonl} are
 * @param recentDifferences last lines of today's file of differences, the newest first
 * @param recentUnknown     last lines of today's file of unknowns, the newest first
 */
public record AcceptanceLeverDTO(String answering, boolean comparing, String answerKey, String answerValue,
                                 String compareKey, String compareValue, String startUpModel, long agreed,
                                 long different, long unknown, String reconciliationDirectory,
                                 List<Map<String, Object>> recentDifferences,
                                 List<Map<String, Object>> recentUnknown) implements Serializable {
}
