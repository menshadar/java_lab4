package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;

/**
 * Кредитна заявка позичальника.
 *
 * @param taxId           ІПН (10 цифр)
 * @param requestedAmount запитувана сума, UAH
 * @param termMonths      строк кредиту в місяцях
 */
public record CreditRequest(
        String taxId,
        BigDecimal requestedAmount,
        int termMonths
) {}
