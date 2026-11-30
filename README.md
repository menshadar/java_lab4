# Лабораторна робота №4 — Високопродуктивні сервіси на віртуальних потоках

**Дисципліна:** Технології розробки на платформі Java, КПІ ім. Ігоря Сікорського
**Тема:** Virtual Threads & Performance Benchmarking (Java 25 LTS)

## Опис проєкту

Сервіс **фінансового скорингу позичальників** (`FinancialScoringEngine`) у трьох незалежних
реалізаціях одного бізнес-сценарію та навантажувальний бенчмарк для їх порівняння.

| Клас | Модель конкурентності |
| --- | --- |
| `ThreadPoolScoringEngine` | `Executors.newFixedThreadPool(n)` — платформні потоки ОС |
| `CompletableFutureScoringEngine` | `supplyAsync` + `CompletableFuture.allOf` на фіксованому пулі |
| `VirtualThreadScoringEngine` | `Executors.newVirtualThreadPerTaskExecutor()` — віртуальні потоки |

Алгоритм (спільний для всіх реалізацій):

1. **Валідація** `CreditRequest` (`CreditRequestValidator`): `taxId` — `\d{10}`, `requestedAmount` ∈ [1000.00; 1 000 000.00],
   `termMonths` ∈ [1; 120]; порушення → `IllegalArgumentException`.
2. **Паралельне опитування** трьох агентств (`CreditHistory`, `BankInternalScoring`, `BlacklistRegistry`)
   з блокуючою затримкою `Thread.sleep()` 300–700 мс та авто-генерацією `score` ∈ [300; 850].
3. **Фінальний бал** `(s1 + s2 + s3) / 3`; якщо хоча б одне агентство повернуло `isBlacklisted == true` —
   `approved = false`, `finalScore = 0`; інакше `approved = finalScore >= 650` (`ScoringRules`).
4. **Вердикт** `ScoringVerdict` з `traceId = "TRACE-FIN-" + UUID` та `processingTimeMs`.

Збій агентства (виняток у підзадачі, переривання потоку) → решта підзадач скасовуються,
кидається `ScoringUnavailableException`; прапорець переривання потоку відновлюється.

Усі класи — у пакеті `ua.kpi.comsys.vthreads`.

## Розрахунок варіанта

`V = N mod 3`, де `N` — номер залікової книжки / порядковий номер у списку групи.

Виконано **варіант V = 2** (`N mod 3 = 2`): «Фінансовий скоринг позичальників».

## Структура

```
build.gradle.kts
settings.gradle.kts
gradle/libs.versions.toml            # каталог версій (JUnit)
src/main/java/ua/kpi/comsys/vthreads/
  CreditRequest, RiskScore, ScoringVerdict      # модель даних
  FinancialScoringEngine                        # API сервісу
  CreditRequestValidator, ScoringRules          # валідація та бізнес-правила
  CreditBureau, SimulatedCreditBureau           # імітація агентств (sleep + random)
  ThreadPoolScoringEngine
  CompletableFutureScoringEngine
  VirtualThreadScoringEngine
  PerformanceBenchmarkMain                      # бенчмарк
src/test/java/ua/kpi/comsys/vthreads/           # JUnit 5
```

## Вимоги

* JDK 25 (Gradle toolchain підтягне його автоматично, якщо JDK 25 не встановлено)
* Gradle 9.1+ (для першого запуску: `gradle wrapper --gradle-version 9.1.0`, далі — `./gradlew`)

## Запуск тестів

```bash
./gradlew test
```

Тести перевіряють валідацію (межі діапазонів), правила скорингу (середнє, поріг 650, чорний список),
а також кожну з трьох реалізацій: коректний вердикт, паралельність (3 × 300 мс ≈ 300 мс, а не 900 мс),
відсутність викликів агентств при невалідній заявці, обробку збою агентства.

## Запуск бенчмарку

```bash
# повний прогін: 1 000 запитів прогріву + 10 000 запитів вимірювання, пул = 200 потоків
./gradlew run

# параметри
./gradlew run --args="--requests=10000 --warmup=1000 --pool=10"
./gradlew run --args="--requests=500 --warmup=50 --pool=50 --minDelay=30 --maxDelay=70"   # швидка перевірка
```

Бенчмарк для кожного підходу виконує прогрів (JIT), після чого запускає `--requests` одночасних запитів
(генератор навантаження працює на віртуальних потоках для всіх підходів, тож не додає платформних потоків)
і виводить порівняльну таблицю:

* **Total, ms** та **Throughput, ops/sec**;
* **Latency p50 / p95 / p99** (мс, від виклику `evaluateRequest` до повернення вердикту, включно з очікуванням у черзі пулу);
* **Peak Thread Count** — `ManagementFactory.getThreadMXBean().getPeakThreadCount()` (лічильник скидається перед фазою виконання);
* **Heap Usage** — `(totalMemory - freeMemory) / (1024 * 1024)`, пікове значення за періодичною вибіркою.

### Примітка про розмір пулу

Завдання пропонує фіксований пул на 10 потоків. За середньої затримки 500 мс і 3 викликів на запит
10 000 запитів на такому пулі займуть ≈ 10 000 × 3 × 0.5 с / 10 ≈ **25 хвилин** на кожен із двох пулових підходів.
Тому за замовчуванням використано пул 200 потоків (типове значення для серверного пулу, ≈ 75 с);
значення з завдання відтворюється через `--pool=10`.

## Аналіз результатів

Після запуску на своїй машині внесіть сюди фактичну таблицю. Очікувана якісна картина:

* **ThreadPool / CompletableFuture** — пропускна здатність обмежена розміром пулу
  (`pool / 3 / 0.5 с` запитів за секунду), латентність p95/p99 швидко зростає через чергу задач;
  `CompletableFuture` не дає виграшу, бо `Thread.sleep()` блокує потік пулу в обох моделях,
  а код складніший за синхронний.
* **Virtual Threads** — кожен виклик агентства отримує власний віртуальний потік; під час `sleep`
  потік паркується і не займає carrier-потік ОС. Час виконання близький до однієї «хвилі»
  (≈ 700 мс + накладні витрати), p50 ≈ 500 мс, кількість платформних потоків — порядку числа ядер CPU,
  при цьому код залишається простим блокуючим.

Для швидкої перевірки (500 запитів, пул 50, затримка 30–70 мс, 1 ядро CPU) отримано:

| Підхід | Total, ms | ops/sec | p50, ms | p95, ms | p99, ms | Threads | Heap, MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| ThreadPool (50) | 1583 | 315.8 | 779.4 | 1431.1 | 1497.1 | 59 | 10 |
| CompletableFuture (50) | 1565 | 319.5 | 790.8 | 1458.7 | 1514.2 | 59 | 4 |
| Virtual Threads | 98 | 5066.6 | 76.6 | 90.2 | 94.0 | 10 | 7 |

(Результати отримано на JDK 21; віртуальні потоки в ній вже стабільні. Для повного прогону на JDK 25
запустіть `./gradlew run` і замініть таблицю власними числами.)
