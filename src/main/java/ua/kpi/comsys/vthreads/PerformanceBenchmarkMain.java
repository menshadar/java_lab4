package ua.kpi.comsys.vthreads;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Навантажувальний бенчмарк трьох реалізацій {@link FinancialScoringEngine}.
 *
 * <p>Аргументи (усі необов'язкові):
 * <ul>
 *   <li>{@code --requests=10000} — кількість запитів у фазі виконання;</li>
 *   <li>{@code --warmup=1000} — кількість запитів у фазі прогріву;</li>
 *   <li>{@code --pool=200} — розмір пулу платформних потоків (ThreadPool, CompletableFuture);</li>
 *   <li>{@code --minDelay=300 --maxDelay=700} — діапазон імітованої затримки агентств, мс.</li>
 * </ul>
 */
public final class PerformanceBenchmarkMain {

    private record Config(int requests, int warmup, int pool, int minDelay, int maxDelay) {}

    private record Result(String name, long totalMs, double throughput,
                          double p50, double p95, double p99,
                          int peakThreads, long heapMb, int failures) {}

    private PerformanceBenchmarkMain() {
    }

    public static void main(String[] args) throws Exception {
        Config cfg = parse(args);
        List<CreditBureau> bureaus = SimulatedCreditBureau.bureaus(cfg.minDelay(), cfg.maxDelay());

        System.out.printf(Locale.ROOT,
                "Java %s | CPU cores: %d | requests=%d, warmup=%d, pool=%d, bureau delay=%d-%d ms%n%n",
                System.getProperty("java.version"), Runtime.getRuntime().availableProcessors(),
                cfg.requests(), cfg.warmup(), cfg.pool(), cfg.minDelay(), cfg.maxDelay());

        List<Result> results = new ArrayList<>();
        results.add(run("ThreadPool (" + cfg.pool() + " threads)", cfg,
                () -> new ThreadPoolScoringEngine(bureaus, cfg.pool())));
        results.add(run("CompletableFuture (" + cfg.pool() + " threads)", cfg,
                () -> new CompletableFutureScoringEngine(bureaus, cfg.pool())));
        results.add(run("Virtual Threads", cfg,
                () -> new VirtualThreadScoringEngine(bureaus)));

        printReport(results);
    }

    private static <E extends CloseableScoringEngine> Result run(
            String name, Config cfg, Supplier<E> factory) throws Exception {
        System.out.println(">>> " + name);
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();

        try (E engine = factory.get()) {
            // Фаза прогріву (Warm-up): JIT, завантаження класів, прогрів пулів.
            System.out.printf("    warm-up: %d requests...%n", cfg.warmup());
            fire(engine, cfg.warmup(), null);

            System.gc();
            Thread.sleep(200);
            threads.resetPeakThreadCount();
            HeapSampler sampler = new HeapSampler();
            sampler.start();

            // Фаза виконання (Execution)
            System.out.printf("    execution: %d concurrent requests...%n", cfg.requests());
            long[] latenciesNanos = new long[cfg.requests()];
            long t0 = System.nanoTime();
            int failures = fire(engine, cfg.requests(), latenciesNanos);
            long totalNanos = System.nanoTime() - t0;

            sampler.finish();
            int peakThreads = threads.getPeakThreadCount();
            long heapMb = Math.max(sampler.peakMb(), usedHeapMb());

            Arrays.sort(latenciesNanos);
            double totalSec = totalNanos / 1e9;
            Result r = new Result(name, totalNanos / 1_000_000, cfg.requests() / totalSec,
                    percentile(latenciesNanos, 50), percentile(latenciesNanos, 95),
                    percentile(latenciesNanos, 99), peakThreads, heapMb, failures);
            System.out.printf(Locale.ROOT, "    done in %.1f s%n%n", totalSec);
            return r;
        }
    }

    /**
     * Запускає {@code count} одночасних клієнтських запитів. Генератор навантаження
     * використовує віртуальні потоки для всіх підходів, тому однаково не додає
     * платформних потоків; вимірюється лише ефект моделі конкурентності всередині сервісу.
     *
     * @return кількість запитів, що завершилися збоєм
     */
    private static int fire(FinancialScoringEngine engine, int count, long[] latenciesNanos)
            throws InterruptedException {
        AtomicLong failures = new AtomicLong();
        try (ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                final int idx = i;
                futures.add(clients.submit(() -> {
                    CreditRequest request = randomRequest();
                    long s = System.nanoTime();
                    try {
                        engine.evaluateRequest(request);
                    } catch (RuntimeException e) {
                        failures.incrementAndGet();
                    } finally {
                        if (latenciesNanos != null) {
                            latenciesNanos[idx] = System.nanoTime() - s;
                        }
                    }
                }));
            }
            for (Future<?> f : futures) {
                try {
                    f.get();
                } catch (ExecutionException e) {
                    failures.incrementAndGet();
                }
            }
        }
        return (int) failures.get();
    }

    private static CreditRequest randomRequest() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        String taxId = String.format(Locale.ROOT, "%010d", r.nextLong(10_000_000_000L));
        BigDecimal amount = BigDecimal.valueOf(r.nextLong(1_000_00, 1_000_000_00 + 1), 2);
        return new CreditRequest(taxId, amount, r.nextInt(1, 121));
    }

    private static double percentile(long[] sortedNanos, int p) {
        int idx = (int) Math.ceil(p / 100.0 * sortedNanos.length) - 1;
        return sortedNanos[Math.max(0, Math.min(idx, sortedNanos.length - 1))] / 1e6;
    }

    private static long usedHeapMb() {
        Runtime rt = Runtime.getRuntime();
        return (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
    }

    private static void printReport(List<Result> results) {
        String line = "-".repeat(118);
        System.out.println("=".repeat(118));
        System.out.println("COMPARATIVE REPORT");
        System.out.println("=".repeat(118));
        System.out.printf(Locale.ROOT, "%-30s | %10s | %11s | %9s | %9s | %9s | %7s | %8s | %5s%n",
                "Approach", "Total, ms", "ops/sec", "p50, ms", "p95, ms", "p99, ms",
                "Threads", "Heap, MB", "Fails");
        System.out.println(line);
        for (Result r : results) {
            System.out.printf(Locale.ROOT,
                    "%-30s | %10d | %11.1f | %9.1f | %9.1f | %9.1f | %7d | %8d | %5d%n",
                    r.name(), r.totalMs(), r.throughput(), r.p50(), r.p95(), r.p99(),
                    r.peakThreads(), r.heapMb(), r.failures());
        }
        System.out.println(line);
        System.out.println("Threads = ManagementFactory.getThreadMXBean().getPeakThreadCount() during the execution phase");
        System.out.println("Heap    = (totalMemory - freeMemory) / 1 MiB, peak of periodic samples");
    }

    private static Config parse(String[] args) {
        int requests = 10_000;
        int warmup = 1_000;
        int pool = 200;
        int minDelay = SimulatedCreditBureau.DEFAULT_MIN_DELAY_MS;
        int maxDelay = SimulatedCreditBureau.DEFAULT_MAX_DELAY_MS;
        for (String a : args) {
            String[] kv = a.replaceFirst("^--", "").split("=", 2);
            if (kv.length != 2) {
                throw new IllegalArgumentException("Bad argument: " + a);
            }
            int v = Integer.parseInt(kv[1]);
            switch (kv[0]) {
                case "requests" -> requests = v;
                case "warmup" -> warmup = v;
                case "pool" -> pool = v;
                case "minDelay" -> minDelay = v;
                case "maxDelay" -> maxDelay = v;
                default -> throw new IllegalArgumentException("Unknown argument: " + a);
            }
        }
        return new Config(requests, warmup, pool, minDelay, maxDelay);
    }

    /** Періодично знімає показник Heap, щоб зафіксувати пікове споживання. */
    private static final class HeapSampler {
        private volatile boolean running = true;
        private volatile long peakMb;
        private final Thread thread = new Thread(() -> {
            while (running) {
                peakMb = Math.max(peakMb, usedHeapMb());
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "heap-sampler");

        HeapSampler() {
            thread.setDaemon(true);
        }

        void start() {
            thread.start();
        }

        void finish() throws InterruptedException {
            running = false;
            thread.join();
        }

        long peakMb() {
            return peakMb;
        }
    }
}
