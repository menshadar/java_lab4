package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CreditRequestValidatorTest {

    private static CreditRequest req(String tax, String amount, int term) {
        return new CreditRequest(tax, amount == null ? null : new BigDecimal(amount), term);
    }

    @Test
    void acceptsValidRequestAndBoundaries() {
        assertDoesNotThrow(() -> CreditRequestValidator.validate(req("1234567890", "50000.00", 12)));
        assertDoesNotThrow(() -> CreditRequestValidator.validate(req("0000000000", "1000.00", 1)));
        assertDoesNotThrow(() -> CreditRequestValidator.validate(req("9999999999", "1000000.00", 120)));
    }

    @Test
    void rejectsNullRequest() {
        assertThrows(IllegalArgumentException.class, () -> CreditRequestValidator.validate(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "123456789", "12345678901", "12345abcde", "123 456 78", "١٢٣٤٥٦٧٨٩٠"})
    void rejectsInvalidTaxId(String taxId) {
        assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(req(taxId, "5000", 12)));
    }

    @Test
    void rejectsNullTaxId() {
        assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(req(null, "5000", 12)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"999.99", "0", "-5000", "1000000.01"})
    void rejectsAmountOutOfRange(String amount) {
        assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(req("1234567890", amount, 12)));
    }

    @Test
    void rejectsNullAmount() {
        assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(req("1234567890", null, 12)));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 121, 1000})
    void rejectsTermOutOfRange(int term) {
        assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(req("1234567890", "5000", term)));
    }
}
