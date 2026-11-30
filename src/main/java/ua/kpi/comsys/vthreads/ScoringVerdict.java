package ua.kpi.comsys.vthreads;

/**
 * Підсумковий вердикт за кредитною заявкою.
 *
 * @param traceId          ідентифікатор транзакції ("TRACE-FIN-" + UUID)
 * @param request          оригінальна заявка
 * @param finalScore       підсумковий бал (0, якщо є стоп-фактор)
 * @param approved         рішення про схвалення
 * @param processingTimeMs час обробки, мс
 */
public record ScoringVerdict(
        String traceId,
        CreditRequest request,
        int finalScore,
        boolean approved,
        long processingTimeMs
) {}
