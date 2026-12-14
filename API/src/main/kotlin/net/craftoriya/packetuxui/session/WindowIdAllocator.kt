package net.craftoriya.packetuxui.session

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Allocates rotating container window IDs in [MIN_WINDOW_ID]..[MAX_WINDOW_ID] per player.
 *
 * Never returns `0` (reserved for the player's own inventory in Minecraft protocol).
 * Using a fresh window ID on every open/transition ensures that any delayed client
 * `CLICK_WINDOW` or `CLOSE_WINDOW` packets from a previous menu are cleanly rejected.
 */
class WindowIdAllocator(
    private val minId: Int = MIN_WINDOW_ID,
    private val maxId: Int = MAX_WINDOW_ID
) {
    init {
        require(minId in 1..126) { "minId must be in 1..126, got $minId" }
        require(maxId in minId..126) { "maxId must be in $minId..126, got $maxId" }
    }

    private val counters = ConcurrentHashMap<UUID, AtomicInteger>()

    fun next(playerUuid: UUID): Int {
        val counter = counters.computeIfAbsent(playerUuid) { AtomicInteger(minId - 1) }
        return counter.updateAndGet { current ->
            val next = current + 1
            if (next > maxId || next < minId) minId else next
        }
    }

    fun clear(playerUuid: UUID) {
        counters.remove(playerUuid)
    }

    fun clearAll() {
        counters.clear()
    }

    companion object {
        const val MIN_WINDOW_ID = 1
        const val MAX_WINDOW_ID = 100
    }
}
