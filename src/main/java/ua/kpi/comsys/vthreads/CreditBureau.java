package ua.kpi.comsys.vthreads;

/**
 * Зовнішнє оціночне агентство. Виклик є блокуючим (імітація мережевого I/O).
 */
@FunctionalInterface
public interface CreditBureau {

    RiskScore assess(CreditRequest request);
}
