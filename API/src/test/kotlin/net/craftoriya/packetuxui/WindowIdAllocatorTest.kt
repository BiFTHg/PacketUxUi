package net.craftoriya.packetuxui

import net.craftoriya.packetuxui.session.WindowIdAllocator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import java.util.UUID

class WindowIdAllocatorTest {

    @Test
    fun `rotates within range and never allocates zero`() {
        val allocator = WindowIdAllocator(minId = 1, maxId = 3)
        val player = UUID.randomUUID()

        assertEquals(1, allocator.next(player))
        assertEquals(2, allocator.next(player))
        assertEquals(3, allocator.next(player))
        assertEquals(1, allocator.next(player))
    }

    @Test
    fun `isolates counters per player and resets on clear`() {
        val allocator = WindowIdAllocator(minId = 1, maxId = 100)
        val p1 = UUID.randomUUID()
        val p2 = UUID.randomUUID()

        assertEquals(1, allocator.next(p1))
        assertEquals(2, allocator.next(p1))
        assertEquals(1, allocator.next(p2))

        allocator.clear(p1)
        assertEquals(1, allocator.next(p1))
        assertNotEquals(0, allocator.next(p2))
    }
}
