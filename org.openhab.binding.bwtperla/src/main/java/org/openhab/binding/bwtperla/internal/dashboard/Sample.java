package org.openhab.binding.bwtperla.internal.dashboard;

import org.eclipse.jdt.annotation.NonNullByDefault;

/** A stored value of a counter */
@NonNullByDefault
record Sample(long time, double value) {
}
