package ua.kpi.comsys.vthreads;

/**
 * Рушій скорингу, що володіє виконавцем потоків і має бути закритий після використання.
 * На відміну від {@link AutoCloseable#close()}, не кидає перевірених винятків.
 */
public interface CloseableScoringEngine extends FinancialScoringEngine, AutoCloseable {

    @Override
    void close();
}
