package org.openhab.binding.bwtperla.internal.dashboard;

import java.io.IOException;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.servlet.whiteboard.propertytypes.HttpWhiteboardFilterPattern;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Lets browsers ask whether a web file has changed. Otherwise they may mix old and new files after an update.
 */
@Component(service = Filter.class)
@HttpWhiteboardFilterPattern(DashboardTile.RESOURCE_PATH + "/*")
@NonNullByDefault
public class NoStaleFilesFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (response instanceof HttpServletResponse http) {
            http.setHeader("Cache-Control", "no-cache");
        }
        chain.doFilter(request, response);
    }
}
