package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScoringRulesTest {

    private static final CreditRequest REQUEST =
            new CreditRequest("1234567890", new BigDecimal("10000.00"), 12);

    private static ScoringVerdict verdict(RiskScore... scores) {
        return ScoringRules.buildVerdict(REQUEST, List.of(scores), System.nanoTime());
    }

    @Test
    void averagesScoresAndApprovesAtThreshold() {
        ScoringVerdict v = verdict(
                new RiskScore("A", 650, false),
                new RiskScore("B", 650, false),
                new RiskScore("C", 650, false));
        assertEquals(650, v.finalScore());
        assertTrue(v.approved());
    }

    @Test
    void rejectsBelowThreshold() {
        ScoringVerdict v = verdict(
                new RiskScore("A", 650, false),
                new RiskScore("B", 650, false),
                new RiskScore("C", 647, false)); // (1947) / 3 = 649
        assertEquals(649, v.finalScore());
        assertFalse(v.approved());
    }

    @Test
    void blacklistZeroesScoreAndRejects() {
        ScoringVerdict v = verdict(
                new RiskScore("A", 850, false),
                new RiskScore("B", 850, false),
                new RiskScore("C", 850, true));
        assertEquals(0, v.finalScore());
        assertFalse(v.approved());
    }

    @Test
    void traceIdHasExpectedPrefixAndKeepsRequest() {
        ScoringVerdict v = verdict(new RiskScore("A", 700, false));
        assertTrue(v.traceId().startsWith("TRACE-FIN-"));
        assertEquals(REQUEST, v.request());
    }

    @Test
    void emptyScoresAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ScoringRules.buildVerdict(REQUEST, List.of(), System.nanoTime()));
    }
}
