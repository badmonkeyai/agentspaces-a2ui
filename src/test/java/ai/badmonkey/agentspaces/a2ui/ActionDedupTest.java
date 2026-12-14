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

import ai.badmonkey.agentspaces.api.space.Lease;
import ai.badmonkey.agentspaces.api.space.Space;
import ai.badmonkey.agentspaces.identity.PeerIdentity;
import ai.badmonkey.agentspaces.space.local.LocalSpace;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The pen's action deduplication: two people's clicks at the same instant are both handed out, the remembered keys
 * stay bounded, and threads that read actions at once never hand one action out twice.
 */
class ActionDedupTest {

    private static final Instant FIXED = Instant.parse("2026-12-14T09:00:00Z");

    private static Space views() {
        return LocalSpace.builder("views", PeerIdentity.generate().agent("test")).build();
    }

    private static void click(Space views, String session, String name) {
        views.write(new SurfaceAction(SurfaceAction.VERSION, "app-desk", "s-1", session, Map.of("name", name), FIXED),
                Lease.of(Duration.ofMinutes(5)), Map.of("kind", "surface-action"));
    }

    @Test
    void twoSessionsClickingAtTheSameInstantAreBothHandedOut() {
        Space views = views();
        click(views, "alice", "approve");
        click(views, "bob", "approve");
        Surfaces pen = new Surfaces(views, "app-desk", InstantSource.fixed(FIXED));
        assertThat(pen.actions()).extracting(SurfaceAction::session).containsExactlyInAnyOrder("alice", "bob");
        assertThat(pen.actions()).as("each once").isEmpty();
    }

    @Test
    void theKeyNamesTheSessionTheSurfaceTheInstantTheNameAndTheCall() {
        SurfaceAction a = new SurfaceAction(SurfaceAction.VERSION, "app", "s-1", "alice", Map.of("name", "go", SurfaceAction.FUNCTION_CALL_ID, "c-7"), FIXED);
        assertThat(Surfaces.actionKey(a)).isEqualTo("alice|s-1|" + FIXED + "|go|c-7");
    }

    @Test
    void theSeenKeysStayBoundedAndForgetTheOldestFirst() {
        SeenKeys keys = new SeenKeys(3);
        for (String k : List.of("a", "b", "c", "d")) {
            assertThat(keys.add(k)).isTrue();
        }
        assertThat(keys.size()).isEqualTo(3);
        assertThat(keys.add("d")).as("still remembered").isFalse();
        assertThat(keys.add("a")).as("the oldest was forgotten").isTrue();
        assertThat(Surfaces.MAX_SEEN_ACTIONS).isEqualTo(10_000);
        assertThatThrownBy(() -> new SeenKeys(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void manyThreadsAddingAtOnceAcceptEachKeyOnceAndStayInBounds() throws Exception {
        SeenKeys keys = new SeenKeys(10_000);
        int threads = 8;
        int perThread = 5_000;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger accepted = new AtomicInteger();
        List<Future<?>> done = new ArrayList<>();
        try {
            for (int t = 0; t < threads; t++) {
                done.add(pool.submit(() -> {
                    start.await();
                    // every thread offers the same keys, so each key is accepted by exactly one thread
                    for (int i = 0; i < perThread; i++) {
                        if (keys.add("k-" + i)) {
                            accepted.incrementAndGet();
                        }
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : done) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(accepted.get()).isEqualTo(perThread);
        assertThat(keys.size()).isEqualTo(perThread);
    }

    @Test
    void penReadsFromManyThreadsHandEachActionOutOnce() throws Exception {
        Space views = views();
        for (int i = 0; i < 40; i++) {
            click(views, "session-" + i, "tap");
        }
        Surfaces pen = new Surfaces(views, "app-desk", InstantSource.fixed(FIXED));
        Set<String> handed = ConcurrentHashMap.newKeySet();
        AtomicInteger total = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<?>> done = new ArrayList<>();
            for (int t = 0; t < 4; t++) {
                done.add(pool.submit(() -> {
                    for (SurfaceAction a : pen.actions()) {
                        handed.add(a.session());
                        total.incrementAndGet();
                    }
                }));
            }
            for (Future<?> f : done) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(total.get()).as("no action twice").isEqualTo(40);
        assertThat(handed).hasSize(40);
    }
}
