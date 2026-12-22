package ru.grioo.sysDesignGame.simulation;

import org.jspecify.annotations.NonNull;
import ru.grioo.sysDesignGame.domain.SimRequest;
import java.util.Comparator;

public record SimEvent(
        long timeUs,
        long sequence,
        EventType type,
        String nodeId,
        SimRequest request
) implements Comparable<SimEvent> {

    private static final Comparator<SimEvent> EVENT_COMPARATOR =
            Comparator.comparingLong(SimEvent::timeUs)
                    .thenComparingLong(SimEvent::sequence);

    @Override
    public int compareTo(@NonNull SimEvent other) {
        return EVENT_COMPARATOR.compare(this, other);
    }
}
