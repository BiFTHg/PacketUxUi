package net.craftoriya.packetuxui.menu

import net.craftoriya.packetuxui.cooldown.CooldownPolicy
import net.craftoriya.packetuxui.session.MenuSession
import net.craftoriya.packetuxui.types.ClickExecutionThread
import net.craftoriya.packetuxui.types.InventoryType
import net.kyori.adventure.text.Component

/**
 * Base class for all packet-driven menus.
 *
 * Subclasses implement [render] to populate a fresh [MenuCanvas] on open/redraw.
 * For database-backed menus, override [onLoad] — it is automatically launched inside
 * the [MenuSession]'s [kotlinx.coroutines.CoroutineScope] and cancelled if the player
 * closes or switches menus before loading completes.
 */
abstract class Menu(
    open var title: Component,
    val type: InventoryType,
    val cooldown: CooldownPolicy = CooldownPolicy.NONE,
    val allowPlayerInventory: Boolean = false,
    val hidePlayerInventory: Boolean = type.isExtendedPlayerInventory,
    val clickThread: ClickExecutionThread = ClickExecutionThread.MAIN_THREAD
) {
    /**
     * Populates [canvas] with the current menu buttons.
     * Called under the session lock whenever the menu is opened or redrawn.
     */
    abstract fun render(canvas: MenuCanvas)

    /**
     * Called synchronously right after the initial open packets are sent.
     */
    open fun onOpen(session: MenuSession) {}

    /**
     * Optional async hook launched automatically in [session]'s coroutine scope after [onOpen].
     * Automatically cancelled if the session is closed or replaced.
     */
    open suspend fun onLoad(session: MenuSession) {}

    /**
     * Called when the session closes (by player, server, menu switch, or disconnect).
     */
    open fun onClose(session: MenuSession) {}
}
