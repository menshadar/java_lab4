package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Підхід 1: класична модель на платформних потоках ОС (фіксований пул).
 * Кожен блокуючий виклик агентства займає потік пулу на весь час очікування.
 */
public final class ThreadPoolScoringEngine implements CloseableScoringEngine {

    private final List<CreditBureau> bureaus;
    private final ExecutorService pool;

    public ThreadPoolScoringEngine(List<CreditBureau> bureaus, int poolSize) {
        if (poolSize <= 0) {
            throw new IllegalArgumentException("poolSize must be positive");
        }
        this.bureaus = List.copyOf(bureaus);
        this.pool = Executors.newFixedThreadPool(poolSize);
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        long start = System.nanoTime();
        CreditRequestValidator.validate(request);

        List<Future<RiskScore>> futures = new ArrayList<>(bureaus.size());
        for (CreditBureau bureau : bureaus) {
            futures.add(pool.submit(() -> bureau.assess(request)));
        }
        try {
            List<RiskScore> scores = new ArrayList<>(futures.size());
            for (Future<RiskScore> f : futures) {
                scores.add(f.get());
            }
            return ScoringRules.buildVerdict(request, scores, start);
        } catch (InterruptedException e) {
            futures.forEach(f -> f.cancel(true));
            Thread.currentThread().interrupt();
            throw new ScoringUnavailableException("Scoring interrupted", e);
        } catch (ExecutionException e) {
            futures.forEach(f -> f.cancel(true));
            throw new ScoringUnavailableException("Credit bureau failed", e.getCause());
        }
    }

    @Override
    public void close() {
        pool.shutdown();
        try {
            if (!pool.awaitTermination(10, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
