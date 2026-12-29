package org.openhab.binding.bwtperla.internal.dashboard;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.core.ui.tiles.Tile;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.servlet.whiteboard.propertytypes.HttpWhiteboardResource;

/**
 * Serves the web files of the dashboard and shows its tile in the UI.
 */
@Component(service = Tile.class, immediate = true)
@HttpWhiteboardResource(pattern = DashboardTile.RESOURCE_PATH + "/*", prefix = "/web")
@NonNullByDefault
public class DashboardTile implements Tile {
    static final String NAME = "Water Dashboard";
    static final String RESOURCE_PATH = "/waterdashboard";

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getUrl() {
        return RESOURCE_PATH + "/index.html";
    }

    @Override
    public @Nullable String getOverlay() {
        return null;
    }

    @Override
    public String getImageUrl() {
        return RESOURCE_PATH + "/tile.svg";
    }
}
