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

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A {@link ChatProgress} in the words of A2A 1.0 and of AG-UI (SPEC §6.1a.7), as plain
 * maps of wire names, so a gateway or a reader that speaks either maps a line with no dependency on a client library.
 *
 * <p>A2A 1.0 {@code TaskStatus}: {@code state} is the enum name ({@code TASK_STATE_REJECTED}); {@code message} is an
 * agent message whose one text part is the line's {@code message} and whose metadata {@code agentspaces.code} is its
 * {@code code}, omitted when both are empty; {@code timestamp} is {@code at}.
 *
 * <p>AG-UI events, for a reader that saw the line before ({@code previous}) and sees it now: {@code RUN_STARTED} the
 * first time; for each new step {@code STEP_STARTED} and {@code STEP_FINISHED} (a tool step also
 * {@code TOOL_CALL_START} and {@code TOOL_CALL_END}); on a change of state, {@code RUN_FINISHED} for {@code completed},
 * {@code RUN_FINISHED} with outcome {@code interrupt} for {@code input-required} and {@code auth-required}, and
 * {@code RUN_ERROR} for {@code failed}, {@code rejected} and {@code canceled}. {@code runId} is the line's {@code id},
 * {@code threadId} its {@code key}.
 *
 * <p>A working line that lapsed with no answer is not a written state: the writer is gone. A reader derives it
 * ({@link #lapsedA2aStatus}, {@link #lapsedAgUi}) as {@code failed}, message {@value #AGENT_STOPPED_WORDS}, code
 * {@link ChatProgress#AGENT_STOPPED}.
 */
public final class ChatProgressMapping {

    /** The metadata key of the code on an A2A status message. */
    public static final String CODE_KEY = "agentspaces.code";
    /** The words of a lapsed working line. */
    public static final String AGENT_STOPPED_WORDS = "The agent stopped.";

    private ChatProgressMapping() {
    }

    /** A2A 1.0's enum name of a task state: {@code auth-required} is {@code TASK_STATE_AUTH_REQUIRED}. */
    public static String a2aState(String state) {
        return "TASK_STATE_" + state.toUpperCase(Locale.ROOT).replace('-', '_');
    }

    /** The line as an A2A 1.0 {@code TaskStatus}. */
    public static Map<String, Object> toA2aStatus(ChatProgress p) {
        return status(p.state(), text(p.message()), text(p.code()), p.at());
    }

    /** The A2A 1.0 {@code TaskStatus} of a working line that lapsed with no answer, seen lapsed at {@code at}. */
    public static Map<String, Object> lapsedA2aStatus(Instant at) {
        return status(TaskStates.FAILED, AGENT_STOPPED_WORDS, ChatProgress.AGENT_STOPPED, at);
    }

    private static Map<String, Object> status(String state, String message, String code, Instant at) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("state", a2aState(state));
        if (!message.isEmpty() || !code.isEmpty()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", "ROLE_AGENT");
            m.put("parts", List.of(Map.of("text", message)));
            if (!code.isEmpty()) {
                m.put("metadata", Map.of(CODE_KEY, code));
            }
            out.put("message", m);
        }
        out.put("timestamp", at.toString());
        return out;
    }

    /**
     * The AG-UI events a reader emits on seeing {@code current}, having seen {@code previous} (null the first time) of
     * the same line.
     */
    public static List<Map<String, Object>> toAgUi(ChatProgress previous, ChatProgress current) {
        List<Map<String, Object>> events = new ArrayList<>();
        if (previous == null) {
            events.add(run("RUN_STARTED", current));
        }
        List<ChatProgress.Step> before = previous == null ? List.of() : previous.steps();
        for (ChatProgress.Step s : current.steps()) {
            if (before.contains(s)) {
                continue;
            }
            events.add(event("STEP_STARTED", "stepName", s.label()));
            if (ChatProgress.Step.TOOL.equals(s.kind())) {
                String call = current.id() + "#" + s.at();
                Map<String, Object> start = event("TOOL_CALL_START", "toolCallId", call);
                start.put("toolCallName", s.ref());
                events.add(start);
                events.add(event("TOOL_CALL_END", "toolCallId", call));
            }
            events.add(event("STEP_FINISHED", "stepName", s.label()));
        }
        if (previous == null || !previous.state().equals(current.state())) {
            String state = current.state();
            if (TaskStates.COMPLETED.equals(state)) {
                Map<String, Object> done = run("RUN_FINISHED", current);
                done.put("outcome", "success");
                events.add(done);
            } else if (TaskStates.isInterrupted(state)) {
                Map<String, Object> paused = run("RUN_FINISHED", current);
                paused.put("outcome", "interrupt");
                Map<String, Object> why = new LinkedHashMap<>();
                why.put("message", text(current.message()));
                why.put("code", text(current.code()));
                paused.put("interrupt", why);
                events.add(paused);
            } else if (TaskStates.isFinal(state)) {
                events.add(error(text(current.message()).isEmpty() ? stockWords(state) : current.message(), text(current.code())));
            }
        }
        return events;
    }

    /** The AG-UI event of a working line that lapsed with no answer. */
    public static Map<String, Object> lapsedAgUi() {
        return error(AGENT_STOPPED_WORDS, ChatProgress.AGENT_STOPPED);
    }

    /** The sentence a {@code RUN_ERROR} carries when the line has no message of its own. */
    static String stockWords(String state) {
        return switch (state) {
            case TaskStates.REJECTED -> "The agent declined the request.";
            case TaskStates.CANCELED -> "The answer was stopped.";
            default -> "The agent could not answer.";
        };
    }

    private static Map<String, Object> error(String message, String code) {
        Map<String, Object> e = event("RUN_ERROR", "message", message);
        if (!code.isEmpty()) {
            e.put("code", code);
        }
        return e;
    }

    private static Map<String, Object> run(String type, ChatProgress p) {
        Map<String, Object> e = event(type, "threadId", p.key());
        e.put("runId", p.id());
        return e;
    }

    private static Map<String, Object> event(String type, String key, Object value) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("type", type);
        e.put(key, value);
        return e;
    }

    private static String text(String s) {
        return s == null ? "" : s;
    }
}
