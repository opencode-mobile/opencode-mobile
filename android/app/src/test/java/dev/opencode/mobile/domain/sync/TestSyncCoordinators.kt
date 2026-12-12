package dev.opencode.mobile.domain.sync

import dev.opencode.mobile.domain.event.FakeForegroundEventStream
import dev.opencode.mobile.domain.event.FakeWorldSignals
import dev.opencode.mobile.domain.event.LiveConnection
import dev.opencode.mobile.domain.event.WorldSignals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay

fun testSyncCoordinator(
    eventStream: LiveConnection,
    worldSignals: WorldSignals = FakeWorldSignals(),
    scope: CoroutineScope,
    nowMs: () -> Long = { System.currentTimeMillis() },
    wait: suspend (Long) -> Unit = { delay(it) },
    headStartMs: Long = SyncPolicy.LEASE_HEAD_START_MS,
): DefaultSyncCoordinator =
    DefaultSyncCoordinator(
        liveConnection = eventStream,
        worldSignals = worldSignals,
        scope = scope,
        nowMs = nowMs,
        wait = wait,
        // No jitter: retries land exactly on 0.5, 1, 2, 4, 8 s.
        unitRandom = { 0.5 },
        headStartMs = headStartMs,
    )

fun testSyncCoordinator(
    eventStream: FakeForegroundEventStream,
    scope: CoroutineScope,
    worldSignals: WorldSignals = FakeWorldSignals(),
    nowMs: () -> Long = { System.currentTimeMillis() },
    wait: suspend (Long) -> Unit = { delay(it) },
    headStartMs: Long = SyncPolicy.LEASE_HEAD_START_MS,
): DefaultSyncCoordinator =
    testSyncCoordinator(
        eventStream = eventStream as LiveConnection,
        worldSignals = worldSignals,
        scope = scope,
        nowMs = nowMs,
        wait = wait,
        headStartMs = headStartMs,
    )
