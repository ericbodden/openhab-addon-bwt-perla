package org.openhab.binding.bwtperla.internal.kit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;

/**
 * Sends notifications through the openHAB Cloud Connector, with the same action that rules use. The connector is
 * optional, so its class is only looked up when it is needed.
 */
@NonNullByDefault
public final class CloudConnector {
    public static final String BUNDLE = "org.openhab.io.openhabcloud";
    public static final String ACTION = BUNDLE + ".NotificationAction";

    public record Notification(String message, String icon, String tag, String title, String referenceId, String onClick) {
        /** in the order of the action; no picture and no buttons */
        private List<@Nullable String> arguments() {
            List<@Nullable String> list = new ArrayList<>(Arrays.asList(message, icon, tag, title, referenceId, onClick));
            list.addAll(Collections.nCopies(4, null));
            return list;
        }
    }

    /** @return the action of the connector, null if it is not installed or not running */
    public static @Nullable Class<?> find(BundleContext context) {
        for (Bundle bundle : context.getBundles()) {
            if (BUNDLE.equals(bundle.getSymbolicName()) && bundle.getState() == Bundle.ACTIVE) {
                try {
                    return bundle.loadClass(ACTION);
                } catch (ClassNotFoundException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * @param recipients addresses of users of the cloud, empty for all
     * @return how many of the calls failed. No details, as they could contain an address.
     */
    public static int send(Class<?> action, Notification notification, List<String> recipients) {
        if (recipients.isEmpty()) {
            return call(action, "sendBroadcastNotification", notification.arguments()) ? 0 : 1;
        }
        int failed = 0;
        for (String recipient : recipients) {
            List<@Nullable String> arguments = notification.arguments();
            arguments.add(0, recipient);
            failed += call(action, "sendNotification", arguments) ? 0 : 1;
        }
        return failed;
    }

    private static boolean call(Class<?> action, String name, List<@Nullable String> arguments) {
        Class<?>[] types = new Class<?>[arguments.size()];
        Arrays.fill(types, String.class);
        try {
            action.getMethod(name, types).invoke(null, arguments.toArray());
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    private CloudConnector() {
    }
}
