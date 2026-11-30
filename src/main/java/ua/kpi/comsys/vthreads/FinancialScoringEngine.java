package ua.kpi.comsys.vthreads;

/**
 * Сервіс фінансового скорингу позичальників.
 */
public interface FinancialScoringEngine {

    /**
     * Оцінює кредитну заявку, паралельно опитуючи оціночні агентства.
     *
     * @param request заявка
     * @return вердикт
     * @throws IllegalArgumentException якщо заявка не пройшла валідацію
     * @throws ScoringUnavailableException якщо агентство зазнало збою I/O або потік було перервано
     */
    ScoringVerdict evaluateRequest(CreditRequest request);
}
