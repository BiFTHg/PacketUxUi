package net.craftoriya.packetuxui.session

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.wrapper.PacketWrapper
import net.craftoriya.packetuxui.protocol.InventorySnapshot
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.UUID

/**
 * Abstraction over PacketEvents packet I/O, Bukkit main-thread scheduling,
 * and player inventory snapshots. Enables deterministic unit testing of [MenuSession]
 * and [net.craftoriya.packetuxui.service.MenuService] without a live Paper server.
 */
interface PacketTransport {
    fun getPlayer(uuid: UUID): Player?
    fun sendPacketSilently(player: Player, wrapper: PacketWrapper<*>)
    fun receivePacketSilently(player: Player, wrapper: PacketWrapper<*>)
    fun getPlayerBottomInventory(player: Player): List<ItemStack>
    fun runOnMainThread(task: () -> Unit)
    fun dispatchConsoleCommand(command: String)
    fun dispatchPlayerCommand(player: Player, command: String)
    fun syncPlayerInventoryOnMainThread(playerUuid: UUID)
}

class PaperPacketTransport(
    private val plugin: Plugin
) : PacketTransport {

    override fun getPlayer(uuid: UUID): Player? = Bukkit.getPlayer(uuid)

    override fun sendPacketSilently(player: Player, wrapper: PacketWrapper<*>) {
        if (!player.isOnline) return
        PacketEvents.getAPI().playerManager.sendPacketSilently(player, wrapper)
    }

    override fun receivePacketSilently(player: Player, wrapper: PacketWrapper<*>) {
        if (!player.isOnline) return
        PacketEvents.getAPI().playerManager.receivePacketSilently(player, wrapper)
    }

    override fun getPlayerBottomInventory(player: Player): List<ItemStack> {
        return InventorySnapshot.capturePlayerBottomInventory(player)
    }

    override fun runOnMainThread(task: () -> Unit) {
        if (Bukkit.isPrimaryThread()) {
            task()
        } else if (plugin.isEnabled) {
            Bukkit.getScheduler().runTask(plugin, Runnable(task))
        }
    }

    override fun dispatchConsoleCommand(command: String) {
        runOnMainThread {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)
        }
    }

    override fun dispatchPlayerCommand(player: Player, command: String) {
        runOnMainThread {
            if (player.isOnline) {
                player.performCommand(command)
            }
        }
    }

    override fun syncPlayerInventoryOnMainThread(playerUuid: UUID) {
        runOnMainThread {
            Bukkit.getPlayer(playerUuid)?.takeIf { it.isOnline }?.updateInventory()
        }
    }
}
