package org.openhab.binding.bwtperla.internal.dashboard;

import java.util.List;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/** Where the history of the counters comes from. */
@NonNullByDefault
interface CounterHistory {
    /** Item and service used for a counter, null if there is no item with a history */
    @Nullable
    String source(Kind kind);

    /** Values in the given time, oldest first */
    List<Sample> read(Kind kind, long from, long to);
}
