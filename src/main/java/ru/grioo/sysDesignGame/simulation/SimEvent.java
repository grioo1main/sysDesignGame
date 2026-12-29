package ru.grioo.sysDesignGame.simulation;

import org.jspecify.annotations.NonNull;
import ru.grioo.sysDesignGame.domain.NodeOutcome;
import ru.grioo.sysDesignGame.domain.SimRequest;

import java.util.Comparator;

/**
 * Событие дискретно-событийной симуляции.
 *
 * <p>Очередь событий упорядочена по времени. При совпадении времени сначала обрабатываются
 * завершения обработки ({@link EventType#PROCESSING_COMPLETE}), затем внешние прибытия:
 * воркер, освободившийся в момент t, должен быть доступен запросу, пришедшему в тот же момент t.
 * Внутри одного типа и времени порядок задаёт монотонный {@code sequence}, поэтому прогон
 * полностью детерминирован.
 *
 * <p>Поле {@code outcome} заполнено только для событий завершения: оно хранит решение узла
 * (время обработки и порт), принятое при поступлении запроса.
 */
public record SimEvent(
        long timeUs,
        long sequence,
        EventType type,
        String nodeId,
        SimRequest request,
        NodeOutcome outcome
) implements Comparable<SimEvent> {

    private static final Comparator<SimEvent> EVENT_COMPARATOR =
            Comparator.comparingLong(SimEvent::timeUs)
                    .thenComparingInt(event -> priority(event.type()))
                    .thenComparingLong(SimEvent::sequence);

    @Override
    public int compareTo(@NonNull SimEvent other) {
        return EVENT_COMPARATOR.compare(this, other);
    }

    private static int priority(EventType type) {
        return switch (type) {
            case PROCESSING_COMPLETE -> 0;
            case EXTERNAL_ARRIVAL -> 1;
        };
    }
}
