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

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An agent's progress on one line of a chat: the A2A task state and at most 20 steps it took
 * (read, tool, write), in the group's {@code views} space. One entry per line ({@link #idFor} the person's line),
 * updated in place, leased {@link #LEASE} and renewed every {@link #RENEW} while working, so an agent that stops
 * mid-answer leaves an entry that lapses and a chat says "the agent stopped". A line that ends in any state but
 * {@code completed} is leased {@link #ENDED_LEASE}, so its reason is still there when the person looks.
 * Type IRI {@code https://badmonkey.ai/agentspaces/a2ui/v1/ChatProgress}.
 *
 * <p>Version 2 (SPEC §6.1a.7) adds the A2A 1.0 task status the record lacked: {@code message}, the
 * plain sentence a person reads (at most {@value #MAX_MESSAGE} UTF-16 code units, no control character), and
 * {@code code}, a short machine word ({@code [a-z][a-z0-9-]{0,63}}, or empty) a renderer can put in its own words. It
 * also takes A2A 1.0's states {@code rejected} and {@code auth-required} ({@link TaskStates#ALL}). Both fields are
 * omitted from the wire while null, and a version 1 value carries neither, so it encodes to exactly the version 1
 * bytes. A version 1 value takes only the six states of {@link TaskStates#V1}. A writer picks the version with
 * {@link A2uiRecords#versionFor(String, java.util.Collection)}: version 2 needs the member hint at level 4.
 *
 * <p>Mapped to A2A 1.0 ({@link ChatProgressMapping#toA2aStatus}): {@code status.state} is the state's enum name,
 * {@code status.message} carries {@code message} as its text part and {@code code} as the metadata
 * {@code agentspaces.code} (omitted when both are empty), and {@code status.timestamp} is {@code at}. Mapped to AG-UI
 * ({@link ChatProgressMapping#toAgUi}): the first sight is {@code RUN_STARTED}, each step {@code STEP_STARTED} and
 * {@code STEP_FINISHED} (a tool step also {@code TOOL_CALL_START} and {@code TOOL_CALL_END}), {@code completed} is
 * {@code RUN_FINISHED}, an interrupted state {@code RUN_FINISHED} with outcome {@code interrupt}, and
 * {@code failed}, {@code rejected} and {@code canceled} are {@code RUN_ERROR} with the message and the code.
 *
 * @param schemaVersion 1 or 2
 * @param id            {@link #idFor} the line
 * @param key           the thread
 * @param inReplyTo     the person's line
 * @param agent         the agent
 * @param state         an A2A task state ({@link TaskStates})
 * @param steps         at most 20, oldest first
 * @param at            when it last changed; the A2A status timestamp
 * @param message       version 2: the sentence a person reads, empty for the stock words
 * @param code          version 2: a short machine word saying why, empty when none
 */
public record ChatProgress(int schemaVersion, String id, String key, String inReplyTo, String agent, String state, List<Step> steps, Instant at,
                           @JsonInclude(JsonInclude.Include.NON_NULL) String message,
                           @JsonInclude(JsonInclude.Include.NON_NULL) String code) {

    public static final int V1 = 1;
    public static final int V2 = 2;
    /** The newest version. */
    public static final int VERSION = V2;
    public static final String IRI = A2uiRecords.NAMESPACE + "ChatProgress";
    public static final String SPACE = "views";
    public static final Duration LEASE = Duration.ofSeconds(30);
    public static final Duration RENEW = Duration.ofSeconds(10);
    /** The lease of a line that ended failed, rejected or canceled, or is interrupted: long enough for a person to read why. */
    public static final Duration ENDED_LEASE = Duration.ofMinutes(5);
    public static final int MAX_STEPS = 20;
    /** The longest message, in UTF-16 code units, as {@link FunctionResponse.Failure}'s. */
    public static final int MAX_MESSAGE = 512;
    /** The longest code. */
    public static final int MAX_CODE = 64;
    private static final Pattern CODE = Pattern.compile("[a-z][a-z0-9-]{0,63}");

    /**
     * The well-known codes (SPEC §6.1a.7). A reader treats any other code as none and reads the message. The refusals
     * (state {@code rejected}): {@link #GUARDRAIL}, {@link #BUDGET}, {@link #NO_MODEL}. The failures (state
     * {@code failed}): {@link #MODEL_REFUSED}, {@link #BUSY}, {@link #TIMEOUT}.
     */
    public static final String GUARDRAIL = "guardrail";
    public static final String BUDGET = "budget";
    /** Routing found no model, or none is bound. */
    public static final String NO_MODEL = "no-model";
    /** The model provider refused the agent's key or account (an authentication or permission error). */
    public static final String MODEL_REFUSED = "model-refused";
    /** The model provider is rate limited or overloaded. */
    public static final String BUSY = "busy";
    /** No answer in time after the tries. */
    public static final String TIMEOUT = "timeout";
    public static final String PERSON_STOPPED = "person-stopped";
    public static final String RUN_STUCK = "run-stuck";
    public static final String CONFIRM = "confirm";
    public static final String SIGN_IN = "sign-in";
    public static final String CONSENT = "consent";
    /** A reader's word for a working line that lapsed with no answer; never written, since the writer is gone. */
    public static final String AGENT_STOPPED = "agent-stopped";

    /** One step: what a person reads, its kind, what it touched (a path, a tool, an entry), and when. */
    public record Step(String label, String kind, String ref, Instant at) {
        public static final String READ = "read";
        public static final String TOOL = "tool";
        public static final String WRITE = "write";
        public static final List<String> KINDS = List.of(READ, TOOL, WRITE);

        public Step {
            label = label == null ? "" : label;
            Objects.requireNonNull(kind, "kind");
            if (!KINDS.contains(kind)) {
                throw new IllegalArgumentException("a step's kind is read, tool or write: " + kind);
            }
            ref = ref == null ? "" : ref;
            Objects.requireNonNull(at, "at");
        }
    }

    /** A line as before version 2: no message and no code (null at version 1, empty at version 2). */
    public ChatProgress(int schemaVersion, String id, String key, String inReplyTo, String agent, String state, List<Step> steps, Instant at) {
        this(schemaVersion, id, key, inReplyTo, agent, state, steps, at, null, null);
    }

    public ChatProgress {
        if (schemaVersion != V1 && schemaVersion != V2) {
            throw new IllegalArgumentException("a ChatProgress has schemaVersion 1 or 2: " + schemaVersion);
        }
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(inReplyTo, "inReplyTo");
        Objects.requireNonNull(agent, "agent");
        state = state == null ? TaskStates.SUBMITTED : state;
        if (schemaVersion == V1) {
            if (!TaskStates.V1.contains(state)) {
                throw new IllegalArgumentException("a version 1 ChatProgress takes the six A2A task states " + TaskStates.V1 + "; write version 2 for " + state);
            }
            if (message != null || code != null) {
                throw new IllegalArgumentException("a version 1 ChatProgress carries no message and no code; write version 2 for them");
            }
        } else {
            TaskStates.require(state);
            message = message == null ? "" : message;
            if (message.length() > MAX_MESSAGE || message.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("a progress message is at most 512 characters with no control character");
            }
            code = code == null ? "" : code;
            if (!code.isEmpty() && !CODE.matcher(code).matches()) {
                throw new IllegalArgumentException("a progress code is empty or [a-z][a-z0-9-]{0,63}: " + code);
            }
        }
        steps = steps == null ? List.of() : List.copyOf(steps);
        if (steps.size() > MAX_STEPS) {
            throw new IllegalArgumentException("a progress entry keeps at most 20 steps: " + steps.size());
        }
        Objects.requireNonNull(at, "at");
    }

    /** The one entry per line. */
    public static String idFor(String inReplyTo) {
        return "progress-" + inReplyTo;
    }

    /** Whether the line ended in a state a person should read a reason for: failed, rejected, canceled, or interrupted. */
    public boolean endedShort() {
        return TaskStates.isFinal(state) && !TaskStates.COMPLETED.equals(state) || TaskStates.isInterrupted(state);
    }

    /** The lease a writer gives this value: {@link #ENDED_LEASE} when {@link #endedShort}, else {@link #LEASE}. */
    public Duration lease() {
        return endedShort() ? ENDED_LEASE : LEASE;
    }

    /**
     * This line in the version a writer chose. Version 1 drops {@code message} and {@code code}, and lowers the states
     * version 1 lacks: {@code rejected} to {@code failed}, {@code auth-required} to {@code input-required}. It invents no
     * reason step. Version 2 takes the defaults.
     */
    public ChatProgress asVersion(int version) {
        if (version == schemaVersion) {
            return this;
        }
        return switch (version) {
            case V1 -> new ChatProgress(V1, id, key, inReplyTo, agent, lowered(state), steps, at, null, null);
            case V2 -> new ChatProgress(V2, id, key, inReplyTo, agent, state, steps, at, message, code);
            default -> throw new IllegalArgumentException("a ChatProgress has schemaVersion 1 or 2: " + version);
        };
    }

    private static String lowered(String state) {
        return switch (state) {
            case TaskStates.REJECTED -> TaskStates.FAILED;
            case TaskStates.AUTH_REQUIRED -> TaskStates.INPUT_REQUIRED;
            default -> state;
        };
    }
}
