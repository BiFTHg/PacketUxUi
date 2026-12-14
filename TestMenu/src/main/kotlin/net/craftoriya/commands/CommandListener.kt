package net.craftoriya.commands

import com.mojang.brigadier.Command
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents
import net.craftoriya.menus.*
import net.craftoriya.packetuxui.service.MenuService
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

class CommandListener(
    plugin: JavaPlugin,
    private val service: MenuService,
) {
    private val static3x9 = Static3x9()
    private val dynamic4x9 = Dynamic4x9()
    private val paginated = PaginatedTest()
    private val tabbed = TabbedTest()
    private val asyncProfile = AsyncProfileTest(service)

    init {
        val root = Commands.literal("open_menu")
            .requires { it.sender is Player }

        val subcommands = listOf(
            "static_3x9",
            "dynamic_4x9",
            "paginated",
            "tabbed",
            "async_profile",
            "custom_9x10"
        )

        for (sub in subcommands) {
            root.then(
                Commands.literal(sub).executes { ctx ->
                    val player = ctx.source.sender as? Player ?: return@executes 0
                    when (sub) {
                        "async_profile" -> asyncProfile.openProfile(player)
                        "custom_9x10" -> asyncProfile.openExtended9x10(player)
                        "static_3x9" -> service.open(player, static3x9.getMenu())
                        "paginated" -> service.open(player, paginated.getMenu())
                        "tabbed" -> service.open(player, tabbed.getMenu())
                        else -> service.open(player, dynamic4x9.getMenu())
                    }
                    Command.SINGLE_SUCCESS
                }
            )
        }

        plugin.lifecycleManager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
            event.registrar().register(root.build(), "Open PacketUxUi test menus")
        }
    }
}
