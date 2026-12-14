package net.craftoriya.packetuxui

import net.craftoriya.packetuxui.cooldown.CooldownDecision
import net.craftoriya.packetuxui.cooldown.CooldownPolicy
import net.craftoriya.packetuxui.cooldown.CooldownTracker
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import java.util.UUID

class CooldownTrackerTest {

    @Test
    fun `tracks cooldowns independently per player and enforces both menu and button policies`() {
        var now = 1000L
        val tracker = CooldownTracker(clock = { now })

        val p1 = UUID.randomUUID()
        val p2 = UUID.randomUUID()
        val menuKey = Any()
        val button1 = Any()
        val button2 = Any()

        val menuPolicy = CooldownPolicy(delayMs = 500L, freezeMs = 200L)
        val buttonPolicy = CooldownPolicy(delayMs = 1000L, freezeMs = 300L)

        // First click allowed for p1
        assertEquals(CooldownDecision.Allow, tracker.checkAndRecord(p1, menuKey, menuPolicy, button1, buttonPolicy))

        // Immediately clicking a DIFFERENT button in same menu is still blocked by menuPolicy (500ms)
        now = 1100L
        assertInstanceOf(
            CooldownDecision.Reject::class.java,
            tracker.checkAndRecord(p1, menuKey, menuPolicy, button2, CooldownPolicy.NONE)
        )

        // Within menuPolicy freeze window (200ms -> until 1300L), click is Frozen
        now = 1200L
        assertEquals(
            CooldownDecision.Frozen,
            tracker.checkAndRecord(p1, menuKey, menuPolicy, button2, CooldownPolicy.NONE)
        )

        // Player p2 is completely unaffected by p1's cooldown
        assertEquals(CooldownDecision.Allow, tracker.checkAndRecord(p2, menuKey, menuPolicy, button1, buttonPolicy))

        // After menuPolicy expires (1500L), button2 works while button1 is still blocked until 2000L
        now = 1600L
        assertEquals(
            CooldownDecision.Allow,
            tracker.checkAndRecord(p1, menuKey, menuPolicy, button2, CooldownPolicy.NONE)
        )
        assertInstanceOf(
            CooldownDecision.Reject::class.java,
            tracker.checkAndRecord(p1, menuKey, CooldownPolicy.NONE, button1, buttonPolicy)
        )

        // After 2000L, button1 is allowed again
        now = 2100L
        assertEquals(
            CooldownDecision.Allow,
            tracker.checkAndRecord(p1, menuKey, menuPolicy, button1, buttonPolicy)
        )
    }
}
