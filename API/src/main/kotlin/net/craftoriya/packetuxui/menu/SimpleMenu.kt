package net.craftoriya.packetuxui.menu

import net.craftoriya.packetuxui.button.Button
import net.craftoriya.packetuxui.cooldown.CooldownPolicy
import net.craftoriya.packetuxui.types.ClickExecutionThread
import net.craftoriya.packetuxui.types.InventoryType
import net.kyori.adventure.text.Component

open class SimpleMenu(
    title: Component,
    type: InventoryType,
    private val staticButtons: Map<Int, Button> = emptyMap(),
    cooldown: CooldownPolicy = CooldownPolicy.NONE,
    allowPlayerInventory: Boolean = false,
    hidePlayerInventory: Boolean = type.isExtendedPlayerInventory,
    clickThread: ClickExecutionThread = ClickExecutionThread.MAIN_THREAD
) : Menu(title, type, cooldown, allowPlayerInventory, hidePlayerInventory, clickThread) {

    override fun render(canvas: MenuCanvas) {
        canvas.putAll(staticButtons)
    }
}
