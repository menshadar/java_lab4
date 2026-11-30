package ua.kpi.comsys.vthreads;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Імітація агентства: блокуюча затримка {@code Thread.sleep()} та
 * авто-генерація рейтингу з діапазону [300, 850].
 */
public final class SimulatedCreditBureau implements CreditBureau {

    public static final int MIN_SCORE = 300;
    public static final int MAX_SCORE = 850;
    public static final int DEFAULT_MIN_DELAY_MS = 300;
    public static final int DEFAULT_MAX_DELAY_MS = 700;

    private final String agencyName;
    private final int minDelayMs;
    private final int maxDelayMs;
    private final double blacklistProbability;

    public SimulatedCreditBureau(String agencyName, int minDelayMs, int maxDelayMs,
                                 double blacklistProbability) {
        if (minDelayMs < 0 || maxDelayMs < minDelayMs) {
            throw new IllegalArgumentException("Invalid delay range");
        }
        if (blacklistProbability < 0.0 || blacklistProbability > 1.0) {
            throw new IllegalArgumentException("Probability must be in [0, 1]");
        }
        this.agencyName = agencyName;
        this.minDelayMs = minDelayMs;
        this.maxDelayMs = maxDelayMs;
        this.blacklistProbability = blacklistProbability;
    }

    /** Три агентства зі специфікації із затримкою 300–700 мс. */
    public static java.util.List<CreditBureau> defaultBureaus() {
        return bureaus(DEFAULT_MIN_DELAY_MS, DEFAULT_MAX_DELAY_MS);
    }

    /** Три агентства з довільним діапазоном затримки (зручно для швидких тестів). */
    public static java.util.List<CreditBureau> bureaus(int minDelayMs, int maxDelayMs) {
        return java.util.List.of(
                new SimulatedCreditBureau("CreditHistory", minDelayMs, maxDelayMs, 0.0),
                new SimulatedCreditBureau("BankInternalScoring", minDelayMs, maxDelayMs, 0.0),
                new SimulatedCreditBureau("BlacklistRegistry", minDelayMs, maxDelayMs, 0.05));
    }

    @Override
    public RiskScore assess(CreditRequest request) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        try {
            Thread.sleep(random.nextInt(minDelayMs, maxDelayMs + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScoringUnavailableException(agencyName + " call interrupted", e);
        }
        int score = random.nextInt(MIN_SCORE, MAX_SCORE + 1);
        boolean blacklisted = random.nextDouble() < blacklistProbability;
        return new RiskScore(agencyName, score, blacklisted);
    }
}
