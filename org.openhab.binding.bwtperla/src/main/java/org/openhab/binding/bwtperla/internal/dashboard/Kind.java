package org.openhab.binding.bwtperla.internal.dashboard;

import org.eclipse.jdt.annotation.NonNullByDefault;

/** What has a history: the counters of the device that never start again, and the salt level. The limits are far above what a home can use. */
@NonNullByDefault
enum Kind {
    /** Everything that flows into the house, in litres */
    WATER("blended-water-since-setup", 6000, 200),
    /** The part of it that was fully softened, in litres */
    SOFT("water-since-setup", 6000, 200),
    /** Salt in grams */
    SALT("regenerativ-since-setup", 5000, 5000),
    REGENERATIONS("regeneration-count-since-setup", 6, 3),
    /** Salt level in percent, the only one that is no counter */
    LEVEL("regenerativ-level", 0, 0);

    final String channel;
    final double perHour;
    final double atOnce;

    Kind(String channel, double perHour, double atOnce) {
        this.channel = channel;
        this.perHour = perHour;
        this.atOnce = atOnce;
    }
}
