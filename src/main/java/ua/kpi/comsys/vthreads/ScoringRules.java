package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.UUID;

/**
 * Бізнес-правила Кроків 3–4: обчислення фінального бала, стоп-фактори, вердикт.
 * Спільні для всіх трьох реалізацій, щоб бенчмарк порівнював лише модель конкурентності.
 */
public final class ScoringRules {

    public static final int APPROVAL_THRESHOLD = 650;

    private ScoringRules() {
    }

    public static ScoringVerdict buildVerdict(CreditRequest request,
                                              List<RiskScore> scores,
                                              long startNanos) {
        if (scores.isEmpty()) {
            throw new IllegalArgumentException("No scores to evaluate");
        }
        boolean blacklisted = scores.stream().anyMatch(RiskScore::isBlacklisted);
        int finalScore;
        boolean approved;
        if (blacklisted) {
            finalScore = 0;
            approved = false;
        } else {
            int sum = 0;
            for (RiskScore s : scores) {
                sum += s.score();
            }
            finalScore = sum / scores.size();
            approved = finalScore >= APPROVAL_THRESHOLD;
        }
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
        return new ScoringVerdict("TRACE-FIN-" + UUID.randomUUID(), request,
                finalScore, approved, elapsedMs);
    }
}
