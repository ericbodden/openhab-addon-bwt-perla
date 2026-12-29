package org.openhab.binding.bwtperla.internal.handler;

import java.util.Map;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;
import org.openhab.core.thing.ThingUID;

/**
 * Gets every answer of the devices, whether or not there are items.
 */
@NonNullByDefault
public interface DeviceListener {
    /** @param refresh asks the device for current values */
    void started(ThingUID device, String label, Runnable refresh);

    void stopped(ThingUID device);

    void offline(ThingUID device);

    void current(ThingUID device, CurrentDataDTO data);

    /** Softened water per day of this month */
    void monthly(ThingUID device, Map<String, Integer> litres);

    /** Softened water per month of this year */
    void yearly(ThingUID device, Map<String, Integer> litres);
}
