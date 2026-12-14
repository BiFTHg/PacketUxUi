package net.craftoriya.packetuxui.lifecycle

import net.craftoriya.packetuxui.service.MenuService
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerQuitEvent

class BukkitLifecycleListener(
    private val menuService: MenuService
) : Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) {
        menuService.onExternalClose(event.player.uniqueId, clearPlayerState = true)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onDeath(event: PlayerDeathEvent) {
        menuService.onExternalClose(event.entity.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onWorldChange(event: PlayerChangedWorldEvent) {
        menuService.onExternalClose(event.player.uniqueId)
    }
}
