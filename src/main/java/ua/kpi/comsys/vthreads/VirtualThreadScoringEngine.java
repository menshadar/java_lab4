package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Підхід 3: віртуальні потоки Java.
 * Кожен виклик агентства виконується у власному віртуальному потоці; блокуючий
 * {@code Thread.sleep()} лише паркує віртуальний потік і звільняє carrier-потік ОС.
 * Код лишається простим, синхронним та придатним для налагодження.
 */
public final class VirtualThreadScoringEngine implements CloseableScoringEngine {

    private final List<CreditBureau> bureaus;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public VirtualThreadScoringEngine(List<CreditBureau> bureaus) {
        this.bureaus = List.copyOf(bureaus);
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        long start = System.nanoTime();
        CreditRequestValidator.validate(request);

        List<Future<RiskScore>> futures = new ArrayList<>(bureaus.size());
        for (CreditBureau bureau : bureaus) {
            futures.add(executor.submit(() -> bureau.assess(request)));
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

    /** Закриває виконавець: чекає завершення активних віртуальних потоків (без витоків). */
    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
