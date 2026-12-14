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

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * An agent's request that its surfaces be served as an application for end users: written into the group's
 * {@code views} space beside the surfaces; an app host in the group takes it, serves the page at an address, and sets
 * the application card's host. {@code surfaces} names the surface ids to serve, or is empty for every surface of the
 * app; {@code host} names a host by name or url, or is empty for the group's default; {@code signOn} is {@code idp}
 * (the identity provider of whoever runs the host; the default) or {@code none} (SPEC §6.1a.4), and a host serves an
 * app without a session only for {@code none}. The newest Publish per app is the one in force. {@code options} carries
 * what a host may read beyond the record: {@code unpublish: true} takes the page down (the host drops the route and
 * forgets the sign-on); {@code panels} and {@code arrangement} (an application drafted from declared panels: the
 * panels in the order their author chose, for a host to synthesize the surface); {@code assembled: true} marks such a
 * Publish. Two more keys lay out a page: {@link #NAVIGATION} draws the surfaces as pages a person moves between,
 * as tabs or a rail, the current page in the URL fragment ({@link #navigation}); {@link #LAYOUT} places whole surfaces
 * in the panes of a split ({@link #layout}), or lays the page out as a conversation ({@link #conversation}): a top bar
 * with the app's areas, a chat on the left that grows down the page, the current area's surface on the right, and an
 * optional {@link #BANNER} line at the page's top and foot. A Publish without them draws its surfaces stacked. Version 1.
 */
public record Publish(int schemaVersion, String app, String from, List<String> surfaces, String title, String host, String signOn,
                      Map<String, Object> options, Instant at) {

    public static final int VERSION = 1;
    public static final List<String> SIGN_ONS = List.of("idp", "none");

    public static final String NAVIGATION = "navigation";
    public static final String LAYOUT = "layout";
    /**
     * In a {@link #conversation} or {@link #geo} layout map: a short line a host draws above the app's title in the top
     * bar (a section, a place, a mode). Optional; it rides inside {@code options.layout}, so no entry carries a new field.
     */
    public static final String KICKER = "kicker";
    /**
     * In a {@link #conversation} layout map: one line of plain text a host draws centred at the very top of the page,
     * above the bar, and again at its very foot (a marking a page must carry, a notice every reader must see). Optional;
     * like the {@link #KICKER} it rides inside {@code options.layout}, and the field names no marking scheme.
     */
    public static final String BANNER = "banner";
    /** The longest {@link #BANNER}, in characters: one line on a narrow page. */
    public static final int BANNER_MAX = 120;

    public Publish {
        Objects.requireNonNull(app, "app");
        if (app.isBlank()) {
            throw new IllegalArgumentException("a publish names its app");
        }
        from = from == null ? "" : from;
        surfaces = surfaces == null ? List.of() : List.copyOf(surfaces);
        title = title == null || title.isBlank() ? app : title;
        host = host == null ? "" : host;
        signOn = signOn == null || signOn.isBlank() ? "idp" : signOn;
        if (!SIGN_ONS.contains(signOn)) {
            throw new IllegalArgumentException("signOn must be one of " + SIGN_ONS + ": " + signOn);
        }
        options = options == null ? Map.of() : Map.copyOf(options);
        Objects.requireNonNull(at, "at");
    }

    /** {@code options.navigation}: {@code tabs} or {@code rail} over pages from {@link #navPage}. */
    public static Map<String, Object> navigation(String kind, List<Map<String, Object>> pages) {
        if (!"tabs".equals(kind) && !"rail".equals(kind)) {
            throw new IllegalArgumentException("navigation is tabs or rail: " + kind);
        }
        return Map.of("kind", kind, "pages", List.copyOf(pages));
    }

    /** One page of a navigation: the surface id, its title, and an icon name (blank for none). */
    public static Map<String, Object> navPage(String page, String title, String icon) {
        if (page == null || page.isBlank()) {
            throw new IllegalArgumentException("a navigation page names its surface");
        }
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("page", page);
        m.put("title", title == null || title.isBlank() ? page : title);
        if (icon != null && !icon.isBlank()) {
            m.put("icon", icon);
        }
        return Map.copyOf(m);
    }

    /** {@code options.layout}: a split of two or three panes from {@link #layoutPane}, each holding a whole surface. */
    public static Map<String, Object> layout(List<Map<String, Object>> panes) {
        if (panes.size() < 2 || panes.size() > 3) {
            throw new IllegalArgumentException("a layout has two or three panes: " + panes.size());
        }
        return Map.of("kind", "split", "panes", List.copyOf(panes));
    }

    /** One pane of a layout: the surface id, its share, its minimum in pixels (0 for none), and whether it collapses. */
    public static Map<String, Object> layoutPane(String page, double size, int min, boolean collapsible) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("page", page);
        m.put("size", size);
        if (min > 0) {
            m.put("min", min);
        }
        if (collapsible) {
            m.put("collapsible", true);
        }
        return Map.copyOf(m);
    }

    /**
     * {@code options.layout} as a conversation (the standard page of the advanced apps, 2026-11-11): the surface
     * {@code chat} in the left pane, {@code size} of the width (0.2 to 0.6; 0 for 0.4), growing down the page as a person
     * chats; the areas from {@link #area} as menu items in the top bar, each a whole surface drawn in the right pane, which
     * stays in view. The chat stays the same across areas.
     */
    public static Map<String, Object> conversation(String chat, double size, List<Map<String, Object>> areas) {
        return conversation(chat, size, areas, "");
    }

    /** A {@link #conversation} with a {@link #KICKER} above the title in its bar (blank for none). */
    public static Map<String, Object> conversation(String chat, double size, List<Map<String, Object>> areas, String kicker) {
        return conversation(chat, size, areas, kicker, "");
    }

    /**
     * A {@link #conversation} with a {@link #KICKER} and a {@link #BANNER} (each blank for none): the banner's trimmed
     * words, one line of at most {@link #BANNER_MAX} characters, which the host draws at the top and the foot of the
     * page. A line break or a longer line is refused here, since a host would draw it as one cut line.
     */
    public static Map<String, Object> conversation(String chat, double size, List<Map<String, Object>> areas, String kicker, String banner) {
        if (chat == null || chat.isBlank()) {
            throw new IllegalArgumentException("a conversation names the chat's page");
        }
        if (areas.isEmpty()) {
            throw new IllegalArgumentException("a conversation has at least one area");
        }
        if (areas.stream().anyMatch(a -> chat.equals(a.get("page")))) {
            throw new IllegalArgumentException("an area is not the chat's page: " + chat);
        }
        double s = size == 0 ? 0.4 : size;
        if (s < 0.2 || s > 0.6) {
            throw new IllegalArgumentException("a conversation's chat takes 0.2 to 0.6 of the width: " + size);
        }
        return withBanner(withKicker(Map.of("kind", "conversation", "chat", chat, "size", s, "areas", List.copyOf(areas)), kicker), banner);
    }

    /** A layout map as it is without a banner, else with the banner's trimmed words under {@link #BANNER}, checked. */
    private static Map<String, Object> withBanner(Map<String, Object> layout, String banner) {
        if (banner == null || banner.isBlank()) {
            return layout;
        }
        String words = banner.strip();
        if (words.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("a banner is one line of text, with no line break or control character: " + words.replaceAll("\\p{Cntrl}", " "));
        }
        if (words.codePointCount(0, words.length()) > BANNER_MAX) {
            throw new IllegalArgumentException("a banner is at most " + BANNER_MAX + " characters: " + words.codePointCount(0, words.length()));
        }
        Map<String, Object> m = new LinkedHashMap<>(layout);
        m.put(BANNER, words);
        return Map.copyOf(m);
    }

    /** Where a GeoLayout window opens: against a side (two on one side stack), or free over the map. */
    public static final List<String> DOCKS = List.of("left", "right", "bottom", "free");

    /**
     * {@code options.layout} as a GeoLayout (srad/agentspaces-geo.md §3.3, GEO-L-01): the surface {@code map}, which holds
     * the app's GeoMap, full screen under a top bar, and each window from {@link #geoWindow} a card over it, opened and
     * closed from the bar's menu. The map's search draws in the bar, and the map opens its selection's details as a window
     * of its own, so neither is named here. Every window names a surface other than the map's, once.
     */
    public static Map<String, Object> geo(String map, List<Map<String, Object>> windows) {
        return geo(map, windows, "");
    }

    /** A {@link #geo} layout with a {@link #KICKER} above the title in its bar (blank for none). */
    public static Map<String, Object> geo(String map, List<Map<String, Object>> windows, String kicker) {
        if (map == null || map.isBlank()) {
            throw new IllegalArgumentException("a GeoLayout names the map's page");
        }
        java.util.Set<Object> seen = new java.util.HashSet<>();
        for (Map<String, Object> w : windows) {
            if (map.equals(w.get("page"))) {
                throw new IllegalArgumentException("a window is not the map's page: " + map);
            }
            if (!seen.add(w.get("page"))) {
                throw new IllegalArgumentException("a page opens in one window: " + w.get("page"));
            }
        }
        return withKicker(Map.of("kind", "geo", "map", map, "windows", List.copyOf(windows)), kicker);
    }

    /** A layout map as it is without a kicker, else with the kicker's trimmed words under {@link #KICKER}. */
    private static Map<String, Object> withKicker(Map<String, Object> layout, String kicker) {
        if (kicker == null || kicker.isBlank()) {
            return layout;
        }
        Map<String, Object> m = new LinkedHashMap<>(layout);
        m.put(KICKER, kicker.strip());
        return Map.copyOf(m);
    }

    /**
     * One window of a {@link #geo} layout: its surface, the words of its menu item, an icon name (empty for none), whether
     * it is open when a person first comes, and where it opens ({@link #DOCKS}; empty for right).
     */
    public static Map<String, Object> geoWindow(String page, String label, String icon, boolean open, String dock) {
        if (page == null || page.isBlank()) {
            throw new IllegalArgumentException("a window names its page");
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("a window has a label: " + page);
        }
        String d = dock == null || dock.isBlank() ? "right" : dock;
        if (!DOCKS.contains(d)) {
            throw new IllegalArgumentException("a window docks left, right, bottom or free: " + dock);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("page", page);
        m.put("label", label);
        if (icon != null && !icon.isBlank()) {
            m.put("icon", icon);
        }
        m.put("open", open);
        m.put("dock", d);
        return Map.copyOf(m);
    }

    /** The most areas a {@link #workspace}'s details hold. */
    public static final int WORKSPACE_AREAS = 6;

    /**
     * {@code options.layout} as a workspace: the surface {@code menu} in a left column (blank for none), the surface
     * {@code chat} in the centre, and the areas from {@link #area} as tabs of a details column on the right, each a whole
     * surface. The menu and the details collapse and resize, and a host keeps their sizes; on a narrow page the menu
     * opens from a button and the details from a drawer. One to {@value #WORKSPACE_AREAS} areas, each surface once.
     */
    public static Map<String, Object> workspace(String menu, String chat, List<Map<String, Object>> areas, String kicker) {
        if (chat == null || chat.isBlank()) {
            throw new IllegalArgumentException("a workspace names the chat's page");
        }
        if (areas.isEmpty() || areas.size() > WORKSPACE_AREAS) {
            throw new IllegalArgumentException("a workspace's details hold one to " + WORKSPACE_AREAS + " areas: " + areas.size());
        }
        java.util.Set<String> seen = new java.util.HashSet<>(List.of(chat));
        if (menu != null && !menu.isBlank() && !seen.add(menu)) {
            throw new IllegalArgumentException("a workspace names a page once: " + menu);
        }
        for (Map<String, Object> a : areas) {
            if (!seen.add(String.valueOf(a.get("page")))) {
                throw new IllegalArgumentException("a workspace names a page once: " + a.get("page"));
            }
        }
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("kind", "workspace");
        if (menu != null && !menu.isBlank()) {
            m.put("menu", Map.of("page", menu, "collapsible", true));
        }
        m.put("chat", Map.of("page", chat));
        m.put("details", Map.of("collapsible", true, "areas", List.copyOf(areas)));
        return withKicker(Map.copyOf(m), kicker);
    }

    /** One area of a {@link #conversation} or a {@link #workspace}: its surface, the words of its menu item, and an icon name (empty for none). */
    public static Map<String, Object> area(String page, String label, String icon) {
        if (page == null || page.isBlank()) {
            throw new IllegalArgumentException("an area names its page");
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("an area has a label: " + page);
        }
        return icon == null || icon.isBlank() ? Map.of("page", page, "label", label) : Map.of("page", page, "label", label, "icon", icon);
    }

    /**
     * In {@code options}: the composable shell, {@code { nav: { kind, pages }, urlState?: { keys } }} from {@link #shell}.
     * A host draws the navigation around each page and each page through its own layout ({@link #PAGE_LAYOUTS}), and
     * mirrors the named page values in the URL. It rides inside {@code options}, so no entry carries a new field; a host
     * that does not know it reads {@link #NAVIGATION} and {@link #LAYOUT} as before.
     */
    public static final String SHELL = "shell";
    /** In {@code options}: each page's own layout ({@link #grid} or {@link #masterDetail}), by page id. */
    public static final String PAGE_LAYOUTS = "pageLayouts";
    /** The navigation kinds of a {@link #shell}: a rail becomes a bottom bar where the page is narrow. */
    public static final List<String> SHELL_NAV_KINDS = List.of("tabs", "rail", "topbar", "bottom-bar");
    /** The gaps of a {@link #grid}, from the look's space unit. */
    public static final List<String> GRID_GAPS = List.of("sm", "md", "lg");
    /** The modes of a {@link #masterDetail}. */
    public static final List<String> MASTER_DETAIL_MODES = List.of("split", "drawer", "auto");
    /** A URL state key, as a design names it. */
    private static final java.util.regex.Pattern URL_KEY = java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_-]{0,63}");

    /**
     * {@code options.shell}: the navigation of {@code kind} ({@link #SHELL_NAV_KINDS}; null or blank for none) over pages
     * from {@link #navPage}, and the page values a host mirrors in the URL ({@code urlState.keys}; empty for none).
     */
    public static Map<String, Object> shell(String kind, List<Map<String, Object>> pages, List<String> urlStateKeys) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        if (kind != null && !kind.isBlank()) {
            if (!SHELL_NAV_KINDS.contains(kind)) {
                throw new IllegalArgumentException("a shell's navigation is one of " + SHELL_NAV_KINDS + ": " + kind);
            }
            if (pages == null || pages.isEmpty()) {
                throw new IllegalArgumentException("a shell's navigation names its pages");
            }
            m.put("nav", Map.of("kind", kind, "pages", List.copyOf(pages)));
        }
        List<String> keys = urlStateKeys == null ? List.of() : urlStateKeys;
        for (String k : keys) {
            if (k == null || !URL_KEY.matcher(k).matches()) {
                throw new IllegalArgumentException("a URL state key is a name of letters, digits, _ and -: " + k);
            }
        }
        if (!keys.isEmpty()) {
            m.put("urlState", Map.of("keys", List.copyOf(keys)));
        }
        return Map.copyOf(m);
    }

    /**
     * A page's layout as a grid: {@code columns} (1 to 12; 0 for 12) at full width, six where it is narrower than 1024
     * px and one below 640 px, with a gap of {@code sm}, {@code md} or {@code lg} (blank for md), over areas from
     * {@link #gridArea}, each surface once.
     */
    public static Map<String, Object> grid(int columns, String gap, List<Map<String, Object>> areas) {
        if (columns < 0 || columns > 12) {
            throw new IllegalArgumentException("a grid has 1 to 12 columns: " + columns);
        }
        if (gap != null && !gap.isBlank() && !GRID_GAPS.contains(gap)) {
            throw new IllegalArgumentException("a grid's gap is sm, md or lg: " + gap);
        }
        if (areas == null || areas.isEmpty()) {
            throw new IllegalArgumentException("a grid holds at least one area");
        }
        java.util.Set<Object> seen = new java.util.HashSet<>();
        for (Map<String, Object> a : areas) {
            if (!seen.add(a.get("surface"))) {
                throw new IllegalArgumentException("a grid names a surface once: " + a.get("surface"));
            }
        }
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("kind", "grid");
        m.put("columns", columns == 0 ? 12 : columns);
        m.put("gap", gap == null || gap.isBlank() ? "md" : gap);
        m.put("areas", List.copyOf(areas));
        return Map.copyOf(m);
    }

    /** One area of a {@link #grid}: its surface, a label (blank for the surface id), and its spans (0 for the default). */
    public static Map<String, Object> gridArea(String surface, String label, int colSpan, int rowSpan, int mdSpan, int smSpan) {
        if (surface == null || surface.isBlank()) {
            throw new IllegalArgumentException("a grid area names its surface");
        }
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("surface", surface);
        if (label != null && !label.isBlank()) {
            m.put("label", label);
        }
        span(m, "colSpan", colSpan, 12);
        span(m, "rowSpan", rowSpan, 12);
        span(m, "mdSpan", mdSpan, 6);
        span(m, "smSpan", smSpan, 1);
        return Map.copyOf(m);
    }

    private static void span(Map<String, Object> m, String key, int value, int max) {
        if (value < 0 || value > max) {
            throw new IllegalArgumentException("a grid area's " + key + " is 1 to " + max + ": " + value);
        }
        if (value > 0) {
            m.put(key, value);
        }
    }

    /**
     * A page's layout as a master beside its detail: the two surfaces, the mode ({@link #MASTER_DETAIL_MODES}; blank for
     * auto), the master's width in split mode (a share such as 38% or a length such as 320px; blank for 38%), the page
     * value that holds the selection (a pointer under /_page/; blank for /_page/selectedId), the words the detail shows
     * while nothing is selected, and labels for the two regions (blank for the surface ids).
     */
    public static Map<String, Object> masterDetail(String master, String detail, String mode, String masterSize, String selectionPath, String emptyDetail,
                                                   String masterLabel, String detailLabel) {
        if (master == null || master.isBlank() || detail == null || detail.isBlank() || master.equals(detail)) {
            throw new IllegalArgumentException("a master-detail names two surfaces: " + master + ", " + detail);
        }
        if (mode != null && !mode.isBlank() && !MASTER_DETAIL_MODES.contains(mode)) {
            throw new IllegalArgumentException("a master-detail's mode is split, drawer or auto: " + mode);
        }
        if (masterSize != null && !masterSize.isBlank() && !masterSize.matches("\\d{1,4}(\\.\\d+)?(%|px|rem)")) {
            throw new IllegalArgumentException("a master-detail's masterSize is a share such as 38% or a length such as 320px: " + masterSize);
        }
        if (selectionPath != null && !selectionPath.isBlank() && !selectionPath.matches("/_page(/[^/]+)+")) {
            throw new IllegalArgumentException("a master-detail's selectionPath is a page value such as /_page/selectedId: " + selectionPath);
        }
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("kind", "master-detail");
        m.put("master", master);
        m.put("detail", detail);
        m.put("mode", mode == null || mode.isBlank() ? "auto" : mode);
        putText(m, "masterSize", masterSize);
        m.put("selectionPath", selectionPath == null || selectionPath.isBlank() ? "/_page/selectedId" : selectionPath);
        putText(m, "emptyDetail", emptyDetail);
        putText(m, "masterLabel", masterLabel);
        putText(m, "detailLabel", detailLabel);
        return Map.copyOf(m);
    }

    private static void putText(Map<String, Object> m, String key, String value) {
        if (value != null && !value.isBlank()) {
            m.put(key, value);
        }
    }
}
