/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.navigation;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The address of what a tab shows, as a web page's URL: a path (network key, page, object id...) and parameters
 * (selected row, inner tab...), e.g. {@code /ieee14/tables/generators?selected=GEN1}. It holds ids only, never network
 * objects: resolving it finds the object, or not if it was removed since.
 *
 * @param path   the decoded path segments
 * @param params the decoded parameters, sorted by name so that equal routes print the same
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public record Route(List<String> path, Map<String, String> params) {

    public Route {
        path = List.copyOf(path);
        params = Collections.unmodifiableMap(new TreeMap<>(params));
    }

    public static Route of(String... path) {
        return new Route(Arrays.asList(path), Map.of());
    }

    /**
     * This route with the parameter {@code name}, or without it if {@code value} is null.
     */
    public Route with(String name, String value) {
        Map<String, String> newParams = new TreeMap<>(params);
        if (value == null) {
            newParams.remove(name);
        } else {
            newParams.put(name, value);
        }
        return new Route(path, newParams);
    }

    public String param(String name) {
        return params.get(name);
    }

    /**
     * Whether {@code other} is the same page, whatever its parameters.
     */
    public boolean samePath(Route other) {
        return other != null && path.equals(other.path);
    }

    /**
     * Parses what {@link #toString} prints.
     */
    public static Route parse(String text) {
        if (!Objects.requireNonNull(text).startsWith("/")) {
            throw new IllegalArgumentException("Not a route: " + text);
        }
        int query = text.indexOf('?');
        String pathText = query < 0 ? text.substring(1) : text.substring(1, query);
        List<String> path = new ArrayList<>();
        if (!pathText.isEmpty()) {
            // -1: keeps a trailing empty segment
            Arrays.stream(pathText.split("/", -1)).map(Route::decode).forEach(path::add);
        }
        Map<String, String> params = new TreeMap<>();
        if (query >= 0 && query < text.length() - 1) {
            for (String param : text.substring(query + 1).split("&")) {
                int equal = param.indexOf('=');
                if (equal < 0) {
                    throw new IllegalArgumentException("Not a route: " + text);
                }
                params.put(decode(param.substring(0, equal)), decode(param.substring(equal + 1)));
            }
        }
        return new Route(path, params);
    }

    @Override
    public String toString() {
        String query = params.entrySet().stream()
                .map(param -> encode(param.getKey()) + "=" + encode(param.getValue()))
                .collect(Collectors.joining("&"));
        return "/" + path.stream().map(Route::encode).collect(Collectors.joining("/")) + (query.isEmpty() ? "" : "?" + query);
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String decode(String text) {
        return URLDecoder.decode(text, StandardCharsets.UTF_8);
    }
}
