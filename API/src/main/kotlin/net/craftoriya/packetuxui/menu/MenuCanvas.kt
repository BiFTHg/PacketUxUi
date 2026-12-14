package net.craftoriya.packetuxui.menu

import net.craftoriya.packetuxui.button.Button
import net.craftoriya.packetuxui.types.InventoryType

/**
 * Isolated slot canvas passed to [Menu.render].
 *
 * Menus populate [MenuCanvas] instead of mutating live shared maps directly,
 * allowing [net.craftoriya.packetuxui.session.MenuSession] to swap the rendered
 * snapshot atomically under the session lock.
 */
class MenuCanvas(val type: InventoryType) {
    private val slots = HashMap<Int, Button>()

    operator fun set(slot: Int, button: Button) {
        require(type.containsSlot(slot)) {
            "Slot $slot is out of bounds for inventory type $type (valid range: 0..${type.lastIndex})"
        }
        slots[slot] = button
    }

    fun putIfAbsent(slot: Int, button: Button) {
        require(type.containsSlot(slot)) {
            "Slot $slot is out of bounds for inventory type $type (valid range: 0..${type.lastIndex})"
        }
        slots.putIfAbsent(slot, button)
    }

    fun putAll(buttons: Map<Int, Button>) {
        for ((slot, button) in buttons) {
            set(slot, button)
        }
    }

    fun remove(slot: Int) {
        slots.remove(slot)
    }

    operator fun get(slot: Int): Button? = slots[slot]

    fun clear() {
        slots.clear()
    }

    fun snapshot(): Map<Int, Button> = HashMap(slots)
}
