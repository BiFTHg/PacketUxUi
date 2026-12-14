package net.craftoriya.packetuxui.protocol

import com.github.retrooper.packetevents.event.PacketListener
import com.github.retrooper.packetevents.event.PacketReceiveEvent
import com.github.retrooper.packetevents.event.PacketSendEvent
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientCloseWindow
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems
import net.craftoriya.packetuxui.service.MenuService
import org.bukkit.entity.Player

/**
 * PacketEvents listener bridging client/server container packets with [MenuService].
 *
 * Because [MenuService] sends all of its own packets via `sendPacketSilently`,
 * [onPacketSend] exclusively observes packets originating from Paper/vanilla or other plugins.
 */
class PacketMenuController(
    private val menuService: MenuService
) : PacketListener {

    override fun onPacketReceive(event: PacketReceiveEvent) {
        val player = event.getPlayer<Player>() ?: return
        when (event.packetType) {
            PacketType.Play.Client.CLOSE_WINDOW -> {
                val packet = WrapperPlayClientCloseWindow(event)
                val session = menuService.getSession(player.uniqueId) ?: return
                if (packet.windowId == session.windowId) {
                    event.isCancelled = true
                    menuService.onClientCloseWindow(player.uniqueId, packet.windowId)
                }
            }

            PacketType.Play.Client.CLICK_WINDOW -> {
                val packet = WrapperPlayClientClickWindow(event)
                val handled = menuService.handleClientClick(player, packet)
                if (handled) {
                    event.isCancelled = true
                }
            }

            else -> Unit
        }
    }

    override fun onPacketSend(event: PacketSendEvent) {
        val player = event.getPlayer<Player>() ?: return
        val session = menuService.getSession(player.uniqueId) ?: return

        when (event.packetType) {
            PacketType.Play.Server.OPEN_WINDOW,
            PacketType.Play.Server.CLOSE_WINDOW -> {
                // Another plugin or vanilla opened/closed a real container — invalidate our packet menu
                menuService.onExternalClose(player.uniqueId)
            }

            PacketType.Play.Server.SET_SLOT -> {
                val packet = WrapperPlayServerSetSlot(event)
                if (packet.windowId == 0 && !session.menu.hidePlayerInventory) {
                    val mappedSlot = InventorySnapshot.mapPlayerWindowSlotToMenuSlot(
                        packet.slot,
                        session.menu.type.baseSize
                    )
                    if (mappedSlot >= session.menu.type.size && session.isActive) {
                        menuService.transport.sendPacketSilently(
                            player,
                            WrapperPlayServerSetSlot(
                                session.windowId,
                                session.nextStateId(),
                                mappedSlot,
                                packet.item
                            )
                        )
                    }
                }
            }

            PacketType.Play.Server.WINDOW_ITEMS -> {
                val packet = WrapperPlayServerWindowItems(event)
                if (packet.windowId == 0 && session.isActive) {
                    // Resync the open packet menu so its bottom inventory reflects the server update
                    session.resync()
                }
            }

            else -> Unit
        }
    }
}
