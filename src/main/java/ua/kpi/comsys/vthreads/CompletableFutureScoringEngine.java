package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Підхід 2: асинхронна модель на CompletableFuture.
 * Запити агентств виконуються через {@code supplyAsync}, результати комбінуються
 * через {@code allOf} + {@code thenApply}. Виконавець — власний фіксований пул
 * платформних потоків (не ForkJoinPool.commonPool, який замалий для блокуючого I/O).
 */
public final class CompletableFutureScoringEngine implements CloseableScoringEngine {

    private final List<CreditBureau> bureaus;
    private final ExecutorService pool;

    public CompletableFutureScoringEngine(List<CreditBureau> bureaus, int poolSize) {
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

        List<CompletableFuture<RiskScore>> futures = bureaus.stream()
                .map(b -> CompletableFuture.supplyAsync(() -> b.assess(request), pool))
                .toList();

        try {
            return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                    .thenApply(ignored -> ScoringRules.buildVerdict(
                            request,
                            futures.stream().map(CompletableFuture::join).toList(),
                            start))
                    .join();
        } catch (CompletionException e) {
            futures.forEach(f -> f.cancel(true));
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new ScoringUnavailableException("Credit bureau failed", cause);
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
