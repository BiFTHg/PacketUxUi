package net.craftoriya.packetuxui.protocol

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.wrapper.PacketWrapper
import io.github.retrooper.packetevents.util.SpigotConversionUtil
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

object PacketUtils {
    fun Player.sendPacket(wrapper: PacketWrapper<*>) {
        PacketEvents.getAPI().playerManager.sendPacket(this, wrapper)
    }

    fun Player.sendPacketSilently(wrapper: PacketWrapper<*>) {
        PacketEvents.getAPI().playerManager.sendPacketSilently(this, wrapper)
    }

    fun Player.receivePacketSilently(wrapper: PacketWrapper<*>) {
        PacketEvents.getAPI().playerManager.receivePacketSilently(this, wrapper)
    }

    val User.player: Player?
        get() = this.uuid?.let { Bukkit.getPlayer(it) }

    val Player.user: User?
        get() = PacketEvents.getAPI().playerManager.getUser(this)

    fun ItemStack.toPacketItemStack(): com.github.retrooper.packetevents.protocol.item.ItemStack {
        return SpigotConversionUtil.fromBukkitItemStack(this)
    }

    fun com.github.retrooper.packetevents.protocol.item.ItemStack.toBukkitItemStack(): ItemStack {
        return SpigotConversionUtil.toBukkitItemStack(this)
    }
}
