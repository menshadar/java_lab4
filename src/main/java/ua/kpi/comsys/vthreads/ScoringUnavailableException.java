package ua.kpi.comsys.vthreads;

/**
 * Збій під час звернення до зовнішнього оціночного агентства
 * (помилка I/O, переривання потоку тощо).
 */
public class ScoringUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ScoringUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
