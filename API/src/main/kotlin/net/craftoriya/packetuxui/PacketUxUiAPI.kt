package net.craftoriya.packetuxui

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.event.PacketListenerCommon
import com.github.retrooper.packetevents.event.PacketListenerPriority
import net.craftoriya.packetuxui.lifecycle.BukkitLifecycleListener
import net.craftoriya.packetuxui.protocol.PacketMenuController
import net.craftoriya.packetuxui.service.MenuService
import net.craftoriya.packetuxui.session.PaperPacketTransport
import org.bukkit.Bukkit
import org.bukkit.event.HandlerList
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.java.JavaPlugin

object PacketUxUiAPI {
    @Volatile
    private var initialized: Boolean = false

    private var service: MenuService? = null
    private var packetListener: PacketListenerCommon? = null
    private var bukkitListener: BukkitLifecycleListener? = null

    fun isInitialized(): Boolean = initialized

    fun getService(): MenuService {
        return service ?: throw IllegalStateException(
            "PacketUxUiAPI is not initialized. Call PacketUxUiAPI.init(plugin) first."
        )
    }

    /**
     * Initializes PacketUxUi and registers its PacketEvents and Bukkit listeners
     * under [plugin]. Does NOT modify PacketEvents global lifecycle (caller or
     * PacketEvents standalone plugin manages PacketEvents init/terminate).
     */
    @Synchronized
    fun init(plugin: Plugin) {
        if (initialized) return

        val packetEvents = PacketEvents.getAPI()
        if (!packetEvents.isLoaded) {
            packetEvents.load()
        }
        if (!packetEvents.isInitialized) {
            packetEvents.init()
        }

        val transport = PaperPacketTransport(plugin)
        val menuService = MenuService(transport = transport)
        val controller = PacketMenuController(menuService).asAbstract(PacketListenerPriority.HIGHEST)
        val lifecycleListener = BukkitLifecycleListener(menuService)

        packetEvents.eventManager.registerListener(controller)
        Bukkit.getPluginManager().registerEvents(lifecycleListener, plugin)

        service = menuService
        packetListener = controller
        bukkitListener = lifecycleListener
        initialized = true
    }

    /**
     * Convenience overload inferring the plugin from PacketEvents (legacy compatibility).
     */
    @Synchronized
    fun init() {
        val plugin = PacketEvents.getAPI().plugin as? JavaPlugin
            ?: throw IllegalStateException("Cannot infer JavaPlugin from PacketEvents. Pass plugin to init(plugin).")
        init(plugin)
    }

    /**
     * Cleanly shuts down PacketUxUi: closes all active menu sessions (cancelling their
     * coroutines) and unregisters only PacketUxUi's own listeners without terminating
     * PacketEvents globally.
     */
    @Synchronized
    fun terminate() {
        if (!initialized) return

        service?.closeAll()
        packetListener?.let { listener ->
            runCatching { PacketEvents.getAPI().eventManager.unregisterListener(listener) }
        }
        bukkitListener?.let { listener ->
            HandlerList.unregisterAll(listener)
        }

        service = null
        packetListener = null
        bukkitListener = null
        initialized = false
    }
}
