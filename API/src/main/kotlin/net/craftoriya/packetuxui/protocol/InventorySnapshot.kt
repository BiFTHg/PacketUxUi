package net.craftoriya.packetuxui.protocol

import com.github.retrooper.packetevents.protocol.item.ItemStack
import io.github.retrooper.packetevents.util.SpigotConversionUtil
import org.bukkit.entity.Player

/**
 * Builds the 36-slot player bottom inventory section of a container `WINDOW_ITEMS` packet.
 *
 * In Minecraft container protocol:
 * - Slots `menuSize .. menuSize + 26` correspond to Bukkit inventory slots `9..35` (main storage).
 * - Slots `menuSize + 27 .. menuSize + 35` correspond to Bukkit inventory slots `0..8` (hotbar).
 */
object InventorySnapshot {
    const val PLAYER_BOTTOM_SLOTS = 36

    fun capturePlayerBottomInventory(player: Player): List<ItemStack> {
        val inv = player.inventory
        val result = ArrayList<ItemStack>(PLAYER_BOTTOM_SLOTS)

        // Main inventory (3 rows: Bukkit slots 9..35)
        for (bukkitSlot in 9..35) {
            val item = inv.getItem(bukkitSlot)
            result.add(if (item == null || item.type.isAir) ItemStack.EMPTY else SpigotConversionUtil.fromBukkitItemStack(item))
        }
        // Hotbar (Bukkit slots 0..8)
        for (bukkitSlot in 0..8) {
            val item = inv.getItem(bukkitSlot)
            result.add(if (item == null || item.type.isAir) ItemStack.EMPTY else SpigotConversionUtil.fromBukkitItemStack(item))
        }
        return result
    }

    /**
     * Converts a player-inventory (`windowId = 0`) container slot (`9..44`) into
     * the corresponding slot inside a packet menu of size [menuSize], or returns `-1`
     * if the slot (crafting/armor/offhand) has no equivalent in a generic container.
     */
    fun mapPlayerWindowSlotToMenuSlot(playerWindowSlot: Int, menuSize: Int): Int {
        return if (playerWindowSlot in 9..44) {
            menuSize + (playerWindowSlot - 9)
        } else {
            -1
        }
    }

    /**
     * Converts a bottom-inventory click slot inside a packet menu of size [menuSize]
     * back to a player-inventory (`windowId = 0`) slot (`9..44`), or `-1` if out of range.
     */
    fun mapMenuSlotToPlayerWindowSlot(menuSlot: Int, menuSize: Int): Int {
        val relative = menuSlot - menuSize
        return if (relative in 0 until PLAYER_BOTTOM_SLOTS) {
            relative + 9
        } else {
            -1
        }
    }
}
