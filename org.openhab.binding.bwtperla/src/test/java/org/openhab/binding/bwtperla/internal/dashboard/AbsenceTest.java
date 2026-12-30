package org.openhab.binding.bwtperla.internal.dashboard;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.types.UnDefType;

class AbsenceTest {
    private static final long MINUTE = 60_000, START = 1_800_000_000_000L;
    private final Absence absence = new Absence();

    private boolean at(int minute, Boolean away, double litres) {
        return absence.isDue(START + minute * MINUTE, away, litres, 0);
    }

    @Test
    void theCisternMayFillAfterLeaving() {
        assertFalse(at(0, false, 100));
        assertFalse(at(1, true, 100));
        assertFalse(at(3, true, 109));
        assertFalse(at(6, true, 109));
        assertFalse(at(60, true, 109));
        assertFalse(at(61, true, 110), "one litre may be the rest of an earlier one");
        assertTrue(at(62, true, 111));
        assertEquals(2, absence.litres());
        assertFalse(at(63, true, 111), "it is not running any more");
    }

    @Test
    void atHomeOrUnknownThereIsNothingToTell() {
        for (int i = 0; i < 60; i++) {
            assertFalse(at(i, false, i * 10));
            assertFalse(at(i, null, i * 10));
        }
        assertFalse(at(61, true, 1000), "leaving begins now");
        assertEquals(0, absence.litres());
    }

    @Test
    void anotherDeviceIsNoWater() {
        assertFalse(at(0, true, 100));
        assertFalse(at(6, true, 100));
        assertFalse(at(7, true, 5));
        assertTrue(at(8, true, 9));
        assertEquals(4, absence.litres());
    }

    @Test
    void onlyAStateThatSaysSoMeansAway() {
        assertEquals(true, WaterService.isAway(OnOffType.OFF));
        assertEquals(false, WaterService.isAway(OnOffType.ON));
        assertEquals(true, WaterService.isAway(new DecimalType(0)));
        assertNull(WaterService.isAway(UnDefType.NULL));
        assertNull(WaterService.isAway(UnDefType.UNDEF));
    }
}
