package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Сувора валідація {@link CreditRequest} (Крок 1 алгоритму).
 */
public final class CreditRequestValidator {

    static final Pattern TAX_ID = Pattern.compile("\\d{10}");
    static final BigDecimal MIN_AMOUNT = new BigDecimal("1000.00");
    static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000.00");
    static final int MIN_TERM = 1;
    static final int MAX_TERM = 120;

    private CreditRequestValidator() {
    }

    public static void validate(CreditRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Credit request must not be null");
        }
        String taxId = request.taxId();
        if (taxId == null || !TAX_ID.matcher(taxId).matches()) {
            throw new IllegalArgumentException(
                    "taxId must consist of exactly 10 digits, but was: " + taxId);
        }
        BigDecimal amount = request.requestedAmount();
        if (amount == null
                || amount.compareTo(MIN_AMOUNT) < 0
                || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException(
                    "requestedAmount must be in range [1000.00, 1000000.00] UAH, but was: " + amount);
        }
        int term = request.termMonths();
        if (term < MIN_TERM || term > MAX_TERM) {
            throw new IllegalArgumentException(
                    "termMonths must be in range [1, 120], but was: " + term);
        }
    }
}
