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
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The canonical generation profile: the six older components are marked deprecated in their catalogs and left out of
 * the profile, every current component carries all four hints, every pairing names a current component, and the
 * profile document is pinned.
 */
class CatalogProfileTest {

    @Test
    void theSixOlderComponentsAreMarkedDeprecatedAndNothingElse() {
        assertThat(CatalogProfile.deprecated(VizCatalog.catalog())).containsExactlyElementsOf(VizCatalog.DEPRECATED);
        assertThat(CatalogProfile.deprecated(WidgetsCatalog.catalog())).containsExactlyElementsOf(WidgetsCatalog.DEPRECATED);
        assertThat(CatalogProfile.deprecated(BlocksCatalog.catalog())).isEmpty();
        assertThat(VizCatalog.DEPRECATED).containsExactly("Chart", "Map", "Graph", "Conversation");
        assertThat(WidgetsCatalog.DEPRECATED).containsExactly("ChatInput", "FileShare");
    }

    @Test
    void theProfileListsTheCurrentComponentsInCatalogOrderWithAllFourHints() {
        List<CatalogProfile.Entry> canonical = CatalogProfile.canonical();
        List<String> expected = new ArrayList<>();
        CatalogProfile.catalogs().forEach((id, catalog) -> Catalogs.componentNames(catalog).stream()
                .filter(n -> !CatalogProfile.deprecated(catalog, n)).forEach(n -> expected.add(id + "/" + n)));
        assertThat(canonical.stream().map(e -> e.catalogId() + "/" + e.component()).toList()).containsExactlyElementsOf(expected);
        assertThat(canonical).as("39 since FlowCanvas (srad/a2ui-remix.md RMX-K-06)").hasSize(39);
        Set<String> names = canonical.stream().map(CatalogProfile.Entry::component).collect(Collectors.toSet());
        for (CatalogProfile.Entry e : canonical) {
            String where = e.catalogId() + "/" + e.component();
            assertThat(e.description()).as(where).isNotBlank();
            assertThat(e.hints().whenToUse()).as(where + " whenToUse").isNotBlank();
            assertThat(e.hints().dataShape()).as(where + " dataShape").isNotBlank();
            assertThat(e.hints().a11yNote()).as(where + " a11yNote").isNotBlank();
            assertThat(e.hints().pairsWith()).as(where + " pairsWith").isNotEmpty();
            assertThat(names).as(where + " pairs only with current components").containsAll(e.hints().pairsWith());
            assertThat(e.hints().pairsWith()).as(where + " does not pair with itself").doesNotContain(e.component());
        }
    }

    @Test
    void theProfileHoldsNoHintsForADeprecatedOrUnknownComponentAndNamesEachReplacement() {
        JsonNode profile = CatalogProfile.document();
        assertThat(profile.path("profileVersion").asInt()).isEqualTo(CatalogProfile.VERSION);
        // every component the profile names is a current component of its catalog
        profile.path("catalogs").fields().forEachRemaining(c -> c.getValue().fieldNames().forEachRemaining(n -> {
            JsonNode catalog = CatalogProfile.catalogs().get(c.getKey());
            assertThat(catalog).as(c.getKey()).isNotNull();
            assertThat(Catalogs.componentNames(catalog)).as(c.getKey()).contains(n);
            assertThat(CatalogProfile.deprecated(catalog, n)).as(c.getKey() + "/" + n).isFalse();
        }));
        for (String n : VizCatalog.DEPRECATED) {
            assertThat(CatalogProfile.hints(VizCatalog.ID, n)).as(n).isEmpty();
            assertThat(CatalogProfile.replacedBy(VizCatalog.ID, n)).as(n).isPresent();
        }
        for (String n : WidgetsCatalog.DEPRECATED) {
            assertThat(CatalogProfile.hints(WidgetsCatalog.ID, n)).as(n).isEmpty();
            assertThat(CatalogProfile.replacedBy(WidgetsCatalog.ID, n)).as(n).isPresent();
        }
        assertThat(CatalogProfile.replacedBy(VizCatalog.ID, "Chart")).contains("agentspaces-viz/Visualize");
        assertThat(CatalogProfile.hints(VizCatalog.ID, "Visualize")).isPresent();
        assertThat(CatalogProfile.canonical("no-such-catalog")).isEmpty();
        Set<String> replaced = new java.util.HashSet<>();
        profile.path("replacedBy").fieldNames().forEachRemaining(replaced::add);
        assertThat(replaced).hasSize(6);
    }

    @Test
    void theProfileDocumentIsPinned() throws IOException {
        String json = new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writerWithDefaultPrettyPrinter()
                .writeValueAsString(new ObjectMapper().treeToValue(CatalogProfile.document(), Map.class)) + "\n";
        Path golden = Path.of("src/test/resources/golden/catalog_profile.json");
        if (!Files.exists(golden)) {
            Files.createDirectories(golden.getParent());
            Files.writeString(golden, json, StandardCharsets.UTF_8);
        }
        assertThat(json).as("the canonical generation profile is pinned; delete the file to regenerate").isEqualTo(Files.readString(golden, StandardCharsets.UTF_8));
    }
}
