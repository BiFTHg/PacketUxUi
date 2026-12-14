package net.craftoriya.packetuxui.cooldown

import net.craftoriya.packetuxui.types.ClickContext

/**
 * Immutable cooldown configuration attached to a [net.craftoriya.packetuxui.button.Button]
 * or a [net.craftoriya.packetuxui.menu.Menu].
 *
 * Runtime per-player expiration state is managed separately by [CooldownTracker],
 * so policies can be safely shared across players and menu instances.
 */
data class CooldownPolicy(
    val delayMs: Long = 0L,
    val onCooldown: ((ClickContext) -> Unit)? = null,
    val freezeMs: Long = 0L
) {
    init {
        require(delayMs >= 0L) { "delayMs must be non-negative, got $delayMs" }
        require(freezeMs >= 0L) { "freezeMs must be non-negative, got $freezeMs" }
    }

    val isEnabled: Boolean get() = delayMs > 0L

    companion object {
        val NONE = CooldownPolicy()
    }
}
