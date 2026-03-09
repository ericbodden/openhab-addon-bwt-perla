/**
 * Copyright (c) 2010-2025 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.bwtperla.internal.api;

import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * Exception for BWT Perla API communication errors.
 *
 * @author OpenHAB Contributors - Initial contribution
 */
@NonNullByDefault
public class BWTPerlaApiException extends Exception {

    private static final long serialVersionUID = 1L;

    public BWTPerlaApiException(String message) {
        super(message);
    }

    public BWTPerlaApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
