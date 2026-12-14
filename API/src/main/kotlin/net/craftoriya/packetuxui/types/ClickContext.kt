package net.craftoriya.packetuxui.types

import com.github.retrooper.packetevents.protocol.item.ItemStack
import net.craftoriya.packetuxui.menu.Menu
import net.craftoriya.packetuxui.session.MenuSession
import org.bukkit.entity.Player

/**
 * Context passed to button click and cooldown handlers.
 */
data class ClickContext(
    val session: MenuSession,
    val player: Player,
    val buttonType: ButtonType,
    val clickType: ClickType,
    val slot: Int,
    val menu: Menu,
    val carriedItem: ItemStack?
)
