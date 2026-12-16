package com.finial.clock.media

import com.finial.clock.domain.PlinthMediaCommand
import com.finial.clock.domain.PlinthMediaCommandsResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCommandCursorTest {

    @Test
    fun `uninitialized cursor ignores historical commands until cursor sync succeeds`() {
        val cursor = MediaCommandCursor()
        assertNull(cursor.syncedSeq)
        assertTrue(cursor.needsResync)

        val stale = cursor.onPollResponse(
            PlinthMediaCommandsResponse(
                latestSeq = 12L,
                commands = listOf(
                    PlinthMediaCommand(seq = 11L, action = "play", positionMillis = null, createdAtMillis = 1_000L),
                    PlinthMediaCommand(seq = 12L, action = "toggle", positionMillis = null, createdAtMillis = 2_000L)
                )
            )
        )
        assertTrue(stale.isEmpty())
        assertEquals(12L, cursor.syncedSeq)
        assertFalse(cursor.needsResync)
    }

    @Test
    fun `markNeedsResync on wifi reconnect drops queued play commands instead of replaying them`() {
        val cursor = MediaCommandCursor()
        cursor.onCursorSynced(latestSeq = 5L)

        // Normal live command arrives while connected
        val live = cursor.onPollResponse(
            PlinthMediaCommandsResponse(
                latestSeq = 6L,
                commands = listOf(
                    PlinthMediaCommand(seq = 6L, action = "pause", positionMillis = null, createdAtMillis = 10_000L)
                )
            )
        )
        assertEquals(1, live.size)
        assertEquals("pause", live.single().action)
        assertEquals(6L, cursor.syncedSeq)

        // Device leaves Wi-Fi / reconnects later; Plinth queued an old play command at seq 7 while offline
        cursor.markNeedsResync()
        val afterReconnect = cursor.onPollResponse(
            PlinthMediaCommandsResponse(
                latestSeq = 7L,
                commands = listOf(
                    PlinthMediaCommand(seq = 7L, action = "play", positionMillis = null, createdAtMillis = 50_000L)
                )
            )
        )
        assertTrue(afterReconnect.isEmpty())
        assertEquals(7L, cursor.syncedSeq)
        assertFalse(cursor.needsResync)

        // Next genuine command issued AFTER Wi-Fi reconnect executes normally
        val postReconnectLive = cursor.onPollResponse(
            PlinthMediaCommandsResponse(
                latestSeq = 8L,
                commands = listOf(
                    PlinthMediaCommand(seq = 8L, action = "next", positionMillis = null, createdAtMillis = 90_000L)
                )
            )
        )
        assertEquals(1, postReconnectLive.size)
        assertEquals("next", postReconnectLive.single().action)
        assertEquals(8L, cursor.syncedSeq)
    }

    @Test
    fun `plinth restart lowering latestSeq resets cursor safely without executing commands`() {
        val cursor = MediaCommandCursor()
        cursor.onCursorSynced(latestSeq = 20L)

        val afterRestart = cursor.onPollResponse(
            PlinthMediaCommandsResponse(
                latestSeq = 1L,
                commands = listOf(
                    PlinthMediaCommand(seq = 1L, action = "play", positionMillis = null, createdAtMillis = 1_000L)
                )
            )
        )
        assertTrue(afterRestart.isEmpty())
        assertEquals(1L, cursor.syncedSeq)
    }
}
