package net.craftoriya.packetuxui

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.PacketEventsAPI
import com.github.retrooper.packetevents.injector.ChannelInjector
import com.github.retrooper.packetevents.manager.player.PlayerManager
import com.github.retrooper.packetevents.manager.protocol.ProtocolManager
import com.github.retrooper.packetevents.manager.server.ServerManager
import com.github.retrooper.packetevents.manager.server.ServerVersion
import com.github.retrooper.packetevents.netty.NettyManager
import io.github.retrooper.packetevents.netty.NettyManagerImpl
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicBoolean

object TestPacketEvents {
    private val initialized = AtomicBoolean(false)

    fun ensureInitialized() {
        if (!initialized.compareAndSet(false, true)) return
        if (PacketEvents.getAPI() != null) return

        val serverManager = Proxy.newProxyInstance(
            ServerManager::class.java.classLoader,
            arrayOf(ServerManager::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getVersion" -> ServerVersion.V_1_21_4
                else -> null
            }
        } as ServerManager

        val protocolManager = Proxy.newProxyInstance(
            ProtocolManager::class.java.classLoader,
            arrayOf(ProtocolManager::class.java)
        ) { _, _, _ -> null } as ProtocolManager

        val playerManager = Proxy.newProxyInstance(
            PlayerManager::class.java.classLoader,
            arrayOf(PlayerManager::class.java)
        ) { _, _, _ -> null } as PlayerManager

        val nettyManager: NettyManager = NettyManagerImpl()

        val injector = Proxy.newProxyInstance(
            ChannelInjector::class.java.classLoader,
            arrayOf(ChannelInjector::class.java)
        ) { _, _, _ -> null } as ChannelInjector

        val api = object : PacketEventsAPI<Any>() {
            override fun load() {}
            override fun isLoaded(): Boolean = true
            override fun init() {}
            override fun isInitialized(): Boolean = true
            override fun terminate() {}
            override fun isTerminated(): Boolean = false
            override fun getPlugin(): Any = Unit
            override fun getServerManager(): ServerManager = serverManager
            override fun getProtocolManager(): ProtocolManager = protocolManager
            override fun getPlayerManager(): PlayerManager = playerManager
            override fun getNettyManager(): NettyManager = nettyManager
            override fun getInjector(): ChannelInjector = injector
        }

        PacketEvents.setAPI(api)
    }
}
