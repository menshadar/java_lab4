package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Один і той самий набір тестів проганяється для всіх трьох реалізацій. */
class ScoringEnginesTest {

    enum Kind {
        THREAD_POOL(b -> new ThreadPoolScoringEngine(b, 10)),
        COMPLETABLE_FUTURE(b -> new CompletableFutureScoringEngine(b, 10)),
        VIRTUAL_THREADS(VirtualThreadScoringEngine::new);

        private final Function<List<CreditBureau>, FinancialScoringEngine> factory;

        Kind(Function<List<CreditBureau>, FinancialScoringEngine> factory) {
            this.factory = factory;
        }

        FinancialScoringEngine create(List<CreditBureau> bureaus) {
            return factory.apply(bureaus);
        }
    }

    private static final CreditRequest VALID =
            new CreditRequest("1234567890", new BigDecimal("25000.00"), 24);

    private static CreditBureau fixed(String name, int score, boolean blacklisted) {
        return r -> new RiskScore(name, score, blacklisted);
    }

    private static void close(FinancialScoringEngine engine) throws Exception {
        ((AutoCloseable) engine).close();
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    @Timeout(10)
    void approvesWhenAverageIsHighEnough(Kind kind) throws Exception {
        FinancialScoringEngine engine = kind.create(List.of(
                fixed("A", 700, false), fixed("B", 650, false), fixed("C", 700, false)));
        try {
            ScoringVerdict v = engine.evaluateRequest(VALID);
            assertEquals(683, v.finalScore());
            assertTrue(v.approved());
            assertTrue(v.traceId().startsWith("TRACE-FIN-"));
            assertEquals(VALID, v.request());
        } finally {
            close(engine);
        }
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    @Timeout(10)
    void rejectsWhenAverageTooLow(Kind kind) throws Exception {
        FinancialScoringEngine engine = kind.create(List.of(
                fixed("A", 400, false), fixed("B", 500, false), fixed("C", 600, false)));
        try {
            ScoringVerdict v = engine.evaluateRequest(VALID);
            assertEquals(500, v.finalScore());
            assertFalse(v.approved());
        } finally {
            close(engine);
        }
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    @Timeout(10)
    void blacklistOverridesEverything(Kind kind) throws Exception {
        FinancialScoringEngine engine = kind.create(List.of(
                fixed("A", 850, false), fixed("B", 850, false), fixed("C", 850, true)));
        try {
            ScoringVerdict v = engine.evaluateRequest(VALID);
            assertEquals(0, v.finalScore());
            assertFalse(v.approved());
        } finally {
            close(engine);
        }
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    @Timeout(10)
    void invalidRequestThrowsBeforeCallingBureaus(Kind kind) throws Exception {
        AtomicInteger calls = new AtomicInteger();
        CreditBureau counting = r -> {
            calls.incrementAndGet();
            return new RiskScore("X", 700, false);
        };
        FinancialScoringEngine engine = kind.create(List.of(counting, counting, counting));
        try {
            assertThrows(IllegalArgumentException.class, () -> engine.evaluateRequest(
                    new CreditRequest("bad", new BigDecimal("5000"), 12)));
            assertThrows(IllegalArgumentException.class, () -> engine.evaluateRequest(null));
            assertEquals(0, calls.get());
        } finally {
            close(engine);
        }
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    @Timeout(10)
    void bureauFailureIsReportedAsScoringUnavailable(Kind kind) throws Exception {
        CreditBureau failing = r -> {
            throw new IllegalStateException("bureau down");
        };
        FinancialScoringEngine engine = kind.create(List.of(
                fixed("A", 700, false), failing, fixed("C", 700, false)));
        try {
            ScoringUnavailableException ex = assertThrows(ScoringUnavailableException.class,
                    () -> engine.evaluateRequest(VALID));
            assertNotNull(ex.getCause());
            assertEquals("bureau down", ex.getCause().getMessage());
        } finally {
            close(engine);
        }
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    @Timeout(10)
    void bureausAreQueriedInParallel(Kind kind) throws Exception {
        int delay = 300;
        CreditBureau slow = r -> {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ScoringUnavailableException("interrupted", e);
            }
            return new RiskScore("S", 700, false);
        };
        FinancialScoringEngine engine = kind.create(List.of(slow, slow, slow));
        try {
            long start = System.nanoTime();
            ScoringVerdict v = engine.evaluateRequest(VALID);
            long wallMs = (System.nanoTime() - start) / 1_000_000;
            assertTrue(wallMs < 3 * delay, "Expected parallel execution, took " + wallMs + " ms");
            assertTrue(v.processingTimeMs() >= delay);
        } finally {
            close(engine);
        }
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    @Timeout(20)
    void simulatedBureausProduceValidVerdicts(Kind kind) throws Exception {
        FinancialScoringEngine engine = kind.create(SimulatedCreditBureau.bureaus(1, 5));
        try {
            for (int i = 0; i < 50; i++) {
                ScoringVerdict v = engine.evaluateRequest(VALID);
                assertTrue(v.finalScore() == 0
                        || (v.finalScore() >= SimulatedCreditBureau.MIN_SCORE
                        && v.finalScore() <= SimulatedCreditBureau.MAX_SCORE));
                assertEquals(v.finalScore() >= 650, v.approved());
            }
        } finally {
            close(engine);
        }
    }
}
