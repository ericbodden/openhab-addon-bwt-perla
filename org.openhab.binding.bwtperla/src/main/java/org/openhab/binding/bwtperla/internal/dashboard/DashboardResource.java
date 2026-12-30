package org.openhab.binding.bwtperla.internal.dashboard;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;
import org.openhab.binding.bwtperla.internal.dashboard.WaterService.Connected;
import org.openhab.core.auth.Role;
import org.openhab.core.io.rest.RESTConstants;
import org.openhab.core.io.rest.RESTResource;
import org.osgi.framework.FrameworkUtil;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.jakartars.whiteboard.JakartarsWhiteboardConstants;
import org.osgi.service.jakartars.whiteboard.propertytypes.JSONRequired;
import org.osgi.service.jakartars.whiteboard.propertytypes.JakartarsApplicationSelect;
import org.osgi.service.jakartars.whiteboard.propertytypes.JakartarsName;
import org.osgi.service.jakartars.whiteboard.propertytypes.JakartarsResource;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;

/**
 * Read-only REST resource of the dashboard. Water in litres, salt in grams. The address and the login code of the
 * device are never part of an answer.
 */
@Component
@JakartarsResource
@JakartarsName(DashboardResource.PATH)
@JakartarsApplicationSelect("(" + JakartarsWhiteboardConstants.JAKARTA_RS_NAME + "=" + RESTConstants.JAX_RS_NAME + ")")
@JSONRequired
@RolesAllowed({ Role.USER, Role.ADMIN })
@Path(DashboardResource.PATH)
@Produces(MediaType.APPLICATION_JSON)
@NonNullByDefault
public class DashboardResource implements RESTResource {

    static final String PATH = "waterdashboard";

    private final WaterService water;

    @Activate
    public DashboardResource(final @Reference WaterService water) {
        this.water = water;
    }

    /** Devices and settings */
    @GET
    @RolesAllowed({ Role.USER, Role.ADMIN })
    @Path("/info")
    public Response info() {
        Map<String, @Nullable Object> info = new LinkedHashMap<>();
        info.put("version", FrameworkUtil.getBundle(DashboardResource.class).getVersion().toString());
        info.put("timeZone", water.zone().getId());
        info.put("devices", water.devices().entrySet().stream().map(e -> {
            Device device = e.getValue().device();
            CurrentDataDTO data = device.current;
            Map<String, @Nullable Object> entry = new LinkedHashMap<>();
            entry.put("id", e.getKey());
            entry.put("label", e.getValue().label());
            entry.put("online", device.online);
            entry.put("firmware", data == null ? null : data.firmwareVersion);
            Map<String, @Nullable Object> sources = new LinkedHashMap<>();
            for (Kind kind : Kind.values()) {
                sources.put(kind.channel, device.history.source(kind));
            }
            entry.put("history", sources);
            entry.put("reading", device.totals.isReading());
            return entry;
        }).toList());
        return Response.ok(info).build();
    }

    /** What is happening now */
    @GET
    @RolesAllowed({ Role.USER, Role.ADMIN })
    @Path("/live")
    public Response live(@QueryParam("device") @Nullable String id) {
        return answer(id, (connected, result) -> {
            Device device = connected.device();
            Settings settings = water.settings();
            synchronized (device) {
                CurrentDataDTO data = device.current;
                LocalDate today = water.currentDate();
                result.put("online", device.online);
                result.put("updated", device.updated);
                result.put("today", device.valuesOfToday(today));
                result.put("usual", device.usual(today));
                if (data == null) {
                    return;
                }
                result.put("flow", data.currentFlowrate);
                result.put("hardnessIn", data.hardnessInDH);
                result.put("hardnessOut", data.hardnessOutDH);
                Double share = device.softShareToday(today);
                result.put("softShare", Device.round(share == null ? device.softShareExpected() : share, 1000));
                result.put("softShareMeasured", share != null);
                result.put("regenerationDays", device.regenerationDays(today));
                result.put("saltLevel", data.regenerativLevel);
                result.put("saltDays", data.regenerativRemainingDays);
                result.put("saltLow", settings.isSaltLow(data.regenerativLevel));
                result.put("saltThreshold", settings.saltLevel());
                result.put("lastRegeneration", device.lastRegeneration());
                result.put("regenerationCount", data.regenerationCountSinceSetup);
                Double resin = device.resinLeft(), litres = device.litresLeft();
                if (resin != null) {
                    result.put("resin", Device.round(resin, 1000));
                    result.put("resinLitres", litres == null ? null : Device.round(litres, 1));
                    result.put("resinNight", Resin.NIGHT_LIMIT);
                }
                Long since = device.regeneratingSince(System.currentTimeMillis());
                if (since != null) {
                    result.put("regenerating", since == 1 ? Map.of() : Map.of("since", since, "until", since + Resin.DURATION));
                }
                Resin.Next next = device.nextRegeneration(today, System.currentTimeMillis());
                result.put("nextRegeneration", next == null ? null : Map.of("time", next.time(), "daytime", next.daytime()));
                result.put("customerService", WaterService.service("customerService", data, settings, water.zone()));
                result.put("technicianService", WaterService.service("technicianService", data, settings, water.zone()));
                result.put("holiday", data.holidayModeStartTime);
                result.put("errors", data.activeErrorIDs == null ? "" : data.activeErrorIDs);
                result.put("problem", data.showError);
                result.put("outOfService", data.outOfService != 0);
                if (device.flow.isLongerThan(settings.continuousHours())) {
                    result.put("running", Map.of("since", device.flow.since(), "litres", Math.round(device.flow.litres())));
                }
            }
        });
    }

    /** All days, and what the counters of the device show */
    @GET
    @RolesAllowed({ Role.USER, Role.ADMIN })
    @Path("/days")
    public Response days(@QueryParam("device") @Nullable String id) {
        return answer(id, (connected, result) -> {
            Device device = connected.device();
            LocalDate today = water.currentDate();
            result.put("today", today.toString());
            result.put("reading", device.totals.isReading());
            result.put("history", device.history.source(Kind.WATER) != null);
            result.put("days", device.days(today));
            result.put("months", device.months(today));
            result.put("saltThreshold", water.settings().saltLevel());
            CurrentDataDTO data = device.current;
            if (data != null) {
                Map<String, Object> total = new LinkedHashMap<>();
                Device.valuesOf(data).forEach((kind, value) -> total.put(kind.name().toLowerCase(), value));
                result.put("total", total);
            }
        });
    }

    private Response answer(@Nullable String id, BiConsumer<Connected, Map<String, @Nullable Object>> fill) {
        Map<String, @Nullable Object> result = new LinkedHashMap<>();
        result.put("time", System.currentTimeMillis());
        result.put("timeZone", water.zone().getId());
        List<String> ids = List.copyOf(water.devices().keySet());
        String wanted = id != null ? id : ids.isEmpty() ? null : ids.get(0);
        Connected connected = wanted == null ? null : water.devices().get(wanted);
        if (id != null && connected == null) {
            return Response.status(Status.NOT_FOUND).entity(Map.of("error", "no such device")).build();
        }
        result.put("configured", connected != null);
        if (wanted != null && connected != null) {
            water.refresh(wanted);
            result.put("device", wanted);
            result.put("colors", water.settings().colors());
            fill.accept(connected, result);
        }
        return Response.ok(result).build();
    }
}
