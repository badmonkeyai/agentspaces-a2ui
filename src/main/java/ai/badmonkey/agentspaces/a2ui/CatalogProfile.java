/*
 * Copyright 2026 Bad Monkey, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */


package ai.badmonkey.agentspaces.a2ui;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The canonical generation profile of the open catalogs: the components a generator or a palette offers. It lists the
 * current components of {@code agentspaces-viz}, {@code agentspaces-widgets} and {@code agentspaces-blocks} in each
 * catalog's order and leaves out every component whose schema says {@code deprecated: true}. Each component carries
 * four hints: when to use it, what it pairs with, the shape of the data it reads, and a note on accessibility. A
 * deprecated component names its replacement ({@link #replacedBy}).
 *
 * <p>The hints live in {@code /catalogs/profile.json}, beside the catalogs, so a hint never changes a catalog's bytes.
 */
public final class CatalogProfile {

    public static final String PROFILE_PATH = "/catalogs/profile.json";
    /** The version of the profile document's shape. */
    public static final int VERSION = 1;

    /** The hints a generator reads for one component. */
    public record Hints(String whenToUse, List<String> pairsWith, String dataShape, String a11yNote) {
        public Hints {
            whenToUse = whenToUse == null ? "" : whenToUse;
            pairsWith = pairsWith == null ? List.of() : List.copyOf(pairsWith);
            dataShape = dataShape == null ? "" : dataShape;
            a11yNote = a11yNote == null ? "" : a11yNote;
        }
    }

    /** One canonical component: its catalog, its name, its catalog description, and its hints. */
    public record Entry(String catalogId, String component, String description, Hints hints) {
        public Entry {
            java.util.Objects.requireNonNull(catalogId, "catalogId");
            java.util.Objects.requireNonNull(component, "component");
            description = description == null ? "" : description;
            hints = hints == null ? new Hints("", List.of(), "", "") : hints;
        }
    }

    private CatalogProfile() {
    }

    /** The open catalogs the profile covers, by id, in order. */
    public static Map<String, JsonNode> catalogs() {
        Map<String, JsonNode> out = new LinkedHashMap<>();
        out.put(VizCatalog.ID, VizCatalog.catalog());
        out.put(WidgetsCatalog.ID, WidgetsCatalog.catalog());
        out.put(BlocksCatalog.ID, BlocksCatalog.catalog());
        out.put(WorkCatalog.ID, WorkCatalog.catalog());
        return out;
    }

    /** The profile document as it ships. */
    public static JsonNode document() {
        return Catalogs.read(PROFILE_PATH);
    }

    /** Whether a catalog marks the component deprecated. */
    public static boolean deprecated(JsonNode catalog, String component) {
        return catalog.path("components").path(component).path("deprecated").asBoolean(false);
    }

    /** The components a catalog marks deprecated, in the catalog's order. */
    public static List<String> deprecated(JsonNode catalog) {
        return Catalogs.componentNames(catalog).stream().filter(n -> deprecated(catalog, n)).toList();
    }

    /** Every canonical component of the open catalogs, catalog by catalog, each in its catalog's order. */
    public static List<Entry> canonical() {
        JsonNode profile = document();
        List<Entry> out = new ArrayList<>();
        catalogs().forEach((id, catalog) -> out.addAll(canonical(id, catalog, profile)));
        return List.copyOf(out);
    }

    /** The canonical components of one open catalog; empty for a catalog the profile does not cover. */
    public static List<Entry> canonical(String catalogId) {
        JsonNode catalog = catalogs().get(catalogId);
        return catalog == null ? List.of() : canonical(catalogId, catalog, document());
    }

    private static List<Entry> canonical(String catalogId, JsonNode catalog, JsonNode profile) {
        List<Entry> out = new ArrayList<>();
        for (String name : Catalogs.componentNames(catalog)) {
            if (!deprecated(catalog, name)) {
                out.add(new Entry(catalogId, name, catalog.path("components").path(name).path("description").asText(""),
                        hints(profile.path("catalogs").path(catalogId).path(name))));
            }
        }
        return List.copyOf(out);
    }

    /** The hints of one component, or empty when the profile has none for it (a deprecated or an unknown component). */
    public static Optional<Hints> hints(String catalogId, String component) {
        JsonNode node = document().path("catalogs").path(catalogId).path(component);
        return node.isObject() ? Optional.of(hints(node)) : Optional.empty();
    }

    /** The replacement of a deprecated component, as {@code <catalog id>/<component>}, or empty. */
    public static Optional<String> replacedBy(String catalogId, String component) {
        JsonNode node = document().path("replacedBy").path(catalogId + "/" + component);
        return node.isTextual() ? Optional.of(node.asText()) : Optional.empty();
    }

    private static Hints hints(JsonNode node) {
        List<String> pairs = new ArrayList<>();
        node.path("pairsWith").forEach(p -> pairs.add(p.asText()));
        return new Hints(node.path("whenToUse").asText(""), pairs, node.path("dataShape").asText(""), node.path("a11yNote").asText(""));
    }
}
