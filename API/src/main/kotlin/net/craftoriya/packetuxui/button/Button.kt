package net.craftoriya.packetuxui.button

import com.github.retrooper.packetevents.protocol.item.ItemStack
import net.craftoriya.packetuxui.cooldown.CooldownPolicy
import net.craftoriya.packetuxui.types.ClickContext
import net.craftoriya.packetuxui.types.ClickExecutionThread

/**
 * Immutable menu button definition.
 *
 * Supports synchronous [onClick] handlers, coroutine [onSuspendClick] handlers
 * (executed inside the active [net.craftoriya.packetuxui.session.MenuSession.scope]),
 * as well as console and player commands.
 */
data class Button(
    val item: ItemStack,
    val onClick: ((ClickContext) -> Unit)? = null,
    val onSuspendClick: (suspend ClickContext.() -> Unit)? = null,
    val cooldown: CooldownPolicy = CooldownPolicy.NONE,
    val consoleCommands: List<String> = emptyList(),
    val playerCommands: List<String> = emptyList(),
    val executionThread: ClickExecutionThread? = null
) {
    val hasAction: Boolean
        get() = onClick != null || onSuspendClick != null || consoleCommands.isNotEmpty() || playerCommands.isNotEmpty()

    companion object {
        fun builder(): ButtonBuilder = ButtonBuilder()
    }
}

inline fun button(block: ButtonBuilder.() -> Unit): Button =
    ButtonBuilder().apply(block).build()
