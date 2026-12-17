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
package ai.badmonkey.agentspaces.a2ui.records;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * The open records of {@code agentspaces-a2ui}: the
 * entries a chat, a file tree and a progress line read, and an agent's answer to a page's function call, under the open namespace {@link #NAMESPACE}. A peer that maps
 * this package names each record {@code NAMESPACE + simple name} on the wire.
 *
 * <p>{@link ChatMessage}, {@link SharedFile} and {@link ChatProgress} have later versions whose new fields are omitted
 * while null, so a version 1 value encodes to exactly the version 1 bytes. SPEC §9.1 rule P1 lets a strict reader refuse
 * a field it does not know, so a member advertises the member hint {@code a2ui.records} at the level it reads
 * ({@link #hint()}), and a writer writes a version into a group only when every member that reads the type advertises
 * that version's {@link #level} ({@link #versionFor(String, Collection)}).
 */
public final class A2uiRecords {

    /** The open namespace of the records. */
    public static final String NAMESPACE = "https://badmonkey.ai/agentspaces/a2ui/v1/";
    /**
     * The member hint a reader advertises, and its value: the level of the records it reads. 3 since slice 6.4 of
     * srad/cards.md (the chat's confirm block, {@link ChatMessage#V3}); 4 since SPEC §6.1a.7
     * ({@link ChatProgress#V2}). A reader at a level reads every version the {@link #level} table puts at or below it.
     */
    public static final String HINT = "a2ui.records";
    public static final String HINT_VALUE = "4";
    /** The five records, in the order the SPEC lists them; {@link FunctionResponse} joined in 0.7.0 and has one version. */
    public static final List<Class<?>> RECORDS = List.of(ChatMessage.class, SharedFile.class, WorkingOn.class, ChatProgress.class, FunctionResponse.class);

    private A2uiRecords() {
    }

    /** The hint a member that reads version 2 advertises (for a node's credential hints). */
    public static Map.Entry<String, String> hint() {
        return Map.entry(HINT, HINT_VALUE);
    }

    /**
     * Whether a writer may write version 2 of {@link ChatMessage} or {@link SharedFile}: true when every reader's hints
     * carry {@code a2ui.records} at 2 or later, and when no member reads the type.
     *
     * @param readerHints the hints of each member that reads the type
     */
    public static boolean writesV2(Collection<Map<String, String>> readerHints) {
        for (Map<String, String> hints : readerHints) {
            String v = hints.get(HINT);
            if (v == null || !v.matches("\\d{1,9}") || Integer.parseInt(v) < 2) {
                return false;
            }
        }
        return true;
    }

    /** The version a writer writes for these readers: 2 when {@link #writesV2} allows it, else 1. */
    public static int versionFor(Collection<Map<String, String>> readerHints) {
        return writesV2(readerHints) ? 2 : 1;
    }

    /**
     * The version a writer writes of a record whose newest version is {@code latest} and whose versions need the level
     * of their own number: the lowest level the readers advertise ({@code a2ui.records}, 1 when a reader names none or a
     * level that does not read), never above {@code latest}; {@code latest} when no member reads the type. It holds for
     * ChatMessage and SharedFile only: a writer of ChatProgress uses {@link #versionFor(String, Collection)}, whose
     * table puts version 2 at level 4.
     */
    public static int versionFor(Collection<Map<String, String>> readerHints, int latest) {
        int v = latest;
        for (Map<String, String> hints : readerHints) {
            String h = hints.get(HINT);
            int level = h != null && h.matches("\\d{1,9}") ? Integer.parseInt(h) : 1;
            v = Math.min(v, Math.max(1, level));
        }
        return v;
    }

    /**
     * The newest version of a record, by its simple name or IRI: 3 for ChatMessage, 2 for SharedFile and ChatProgress, 1
     * for the rest.
     */
    public static int latest(String type) {
        return switch (simple(type)) {
            case "ChatMessage" -> ChatMessage.V3;
            case "SharedFile" -> SharedFile.V2;
            case "ChatProgress" -> ChatProgress.V2;
            default -> 1;
        };
    }

    /**
     * The hint level a reader must advertise to be written a version of a record (by its simple name or IRI), the
     * per-record table of the hint: version 1 of every record needs none (level 1); ChatMessage version 2 and SharedFile
     * version 2 need 2, ChatMessage version 3 needs 3, and ChatProgress version 2 needs 4, since its new states would
     * break a reader at 3. WorkingOn and FunctionResponse have one version.
     */
    public static int level(String type, int version) {
        if (version <= 1) {
            return 1;
        }
        return switch (simple(type)) {
            case "ChatProgress" -> 4;
            default -> version;   // ChatMessage 2 and 3, SharedFile 2: the level is the version
        };
    }

    /**
     * The version a writer writes of a record (by its simple name or IRI) for the members that read it: the newest
     * version whose {@link #level} every reader advertises in {@code a2ui.records} (a reader that names none, or a
     * level that does not read, is at 1); the newest version when no member reads the type.
     *
     * @param type        the record's simple name or IRI
     * @param readerHints the hints of each member that reads the type
     */
    public static int versionFor(String type, Collection<Map<String, String>> readerHints) {
        int lowest = Integer.MAX_VALUE;
        for (Map<String, String> hints : readerHints) {
            String h = hints.get(HINT);
            lowest = Math.min(lowest, h != null && h.matches("\\d{1,9}") ? Math.max(1, Integer.parseInt(h)) : 1);
        }
        for (int v = latest(type); v > 1; v--) {
            if (level(type, v) <= lowest) {
                return v;
            }
        }
        return 1;
    }

    private static String simple(String type) {
        return type == null ? "" : type.substring(type.lastIndexOf('/') + 1);
    }

    /** A path in a tree of files: relative, {@code /}-separated, at most 512 bytes, no empty, {@code .} or {@code ..} segment, no backslash or control character. */
    static boolean validPath(String path) {
        if (path.isEmpty() || path.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 512 || path.startsWith("/")) {
            return false;
        }
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '\\' || c < 0x20 || c == 0x7f) {
                return false;
            }
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                return false;
            }
        }
        return true;
    }

    static String requirePath(String path, String what) {
        if (!validPath(path)) {
            throw new IllegalArgumentException(what + " path must be relative and /-separated, at most 512 bytes, with no empty, . or .. segment"
                    + " and no backslash or control character: " + path);
        }
        return path;
    }
}
