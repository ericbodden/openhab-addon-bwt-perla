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

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Properties;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.binding.bwtperla.internal.api.dto.CurrentDataDTO;
import org.openhab.core.io.net.http.HttpUtil;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;

/**
 * Client for the BWT Perla local REST API.
 *
 * @author OpenHAB Contributors - Initial contribution
 */
@NonNullByDefault
public class BWTPerlaApiClient {

    private static final int TIMEOUT_MS = 10_000;
    private static final String API_PATH = "/api/";
    private static final Type MAP_TYPE = new TypeToken<Map<String, Integer>>() {
    }.getType();

    private final String baseUrl;
    private final Properties httpHeaders;
    private final Gson gson;

    public BWTPerlaApiClient(String hostname, int port, String password) {
        this.baseUrl = "http://" + hostname + ":" + port + API_PATH;
        this.httpHeaders = new Properties();
        String credentials = "user:" + password;
        String encoded = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        this.httpHeaders.put("Authorization", "Basic " + encoded);
        this.gson = new Gson();
    }

    public CurrentDataDTO getCurrentData() throws BWTPerlaApiException {
        String json = executeGet("GetCurrentData");
        try {
            CurrentDataDTO result = gson.fromJson(json, CurrentDataDTO.class);
            if (result == null) {
                throw new BWTPerlaApiException("API returned null response for GetCurrentData");
            }
            return result;
        } catch (JsonSyntaxException e) {
            throw new BWTPerlaApiException("Failed to parse GetCurrentData response", e);
        }
    }

    public Map<String, Integer> getDailyData() throws BWTPerlaApiException {
        return getConsumptionData("GetDailyData");
    }

    public Map<String, Integer> getMonthlyData() throws BWTPerlaApiException {
        return getConsumptionData("GetMonthlyData");
    }

    public Map<String, Integer> getYearlyData() throws BWTPerlaApiException {
        return getConsumptionData("GetYearlyData");
    }

    private Map<String, Integer> getConsumptionData(String endpoint) throws BWTPerlaApiException {
        String json = executeGet(endpoint);
        try {
            Map<String, Integer> result = gson.fromJson(json, MAP_TYPE);
            if (result == null) {
                throw new BWTPerlaApiException("API returned null response for " + endpoint);
            }
            return result;
        } catch (JsonSyntaxException e) {
            throw new BWTPerlaApiException("Failed to parse " + endpoint + " response", e);
        }
    }

    private String executeGet(String endpoint) throws BWTPerlaApiException {
        String url = baseUrl + endpoint;
        try {
            @Nullable
            String response = HttpUtil.executeUrl("GET", url, httpHeaders, null, null, TIMEOUT_MS);
            if (response == null) {
                throw new BWTPerlaApiException("No response from " + url);
            }
            return response;
        } catch (IOException e) {
            throw new BWTPerlaApiException("HTTP request failed for " + url, e);
        }
    }

    // Visible for testing
    String getBaseUrl() {
        return baseUrl;
    }

    // Visible for testing
    String getAuthHeader() {
        return (String) httpHeaders.get("Authorization");
    }
}
