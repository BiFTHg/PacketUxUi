package net.craftoriya.packetuxui.service

import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import net.craftoriya.packetuxui.button.Button
import net.craftoriya.packetuxui.cooldown.CooldownDecision
import net.craftoriya.packetuxui.cooldown.CooldownTracker
import net.craftoriya.packetuxui.menu.Menu
import net.craftoriya.packetuxui.protocol.ClickClassifier
import net.craftoriya.packetuxui.protocol.InventorySnapshot
import net.craftoriya.packetuxui.session.MenuSession
import net.craftoriya.packetuxui.session.PacketTransport
import net.craftoriya.packetuxui.session.WindowIdAllocator
import net.craftoriya.packetuxui.types.ClickContext
import net.craftoriya.packetuxui.types.ClickData
import net.craftoriya.packetuxui.types.ClickExecutionThread
import net.craftoriya.packetuxui.types.ClickType
import org.bukkit.entity.Player
import java.util.Optional
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Central manager for all active packet menu sessions.
 *
 * All sessions are indexed by [UUID] (never by [Player] reference) to prevent memory leaks.
 */
class MenuService(
    internal val transport: PacketTransport,
    private val windowIdAllocator: WindowIdAllocator = WindowIdAllocator(),
    val cooldownTracker: CooldownTracker = CooldownTracker(),
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val exceptionHandler: CoroutineExceptionHandler? = null,
    private val maxNavigationDepth: Int = DEFAULT_MAX_NAVIGATION_DEPTH
) {
    private val sessionIdGenerator = AtomicLong(0L)
    private val sessions = ConcurrentHashMap<UUID, MenuSession>()
    private val navigationStacks = ConcurrentHashMap<UUID, ArrayDeque<Menu>>()
    private val cachedMenus = ConcurrentHashMap<UUID, ConcurrentHashMap<String, Menu>>()

    /**
     * Opens [menu] for [player] as a fresh root menu, clearing any previous navigation
     * back-stack and cancelling the previous session's coroutines.
     */
    fun open(player: Player, menu: Menu): MenuSession {
        val playerUuid = player.uniqueId
        clearNavigationStack(playerUuid)
        val newWindowId = windowIdAllocator.next(playerUuid)
        val newSession = MenuSession(
            sessionId = sessionIdGenerator.incrementAndGet(),
            playerUuid = playerUuid,
            menu = menu,
            initialWindowId = newWindowId,
            service = this,
            transport = transport,
            defaultDispatcher = defaultDispatcher,
            exceptionHandler = exceptionHandler
        )

        val previous = sessions.put(playerUuid, newSession)
        // Do NOT send CloseWindow for the previous session — OpenWindow(newWindowId) replaces it seamlessly
        previous?.invalidate(sendClosePacket = false, syncPlayerInventory = false)

        newSession.openInitial(player)
        runCatching { menu.onOpen(newSession) }
        newSession.scope.launch(defaultDispatcher) {
            if (newSession.isActive) {
                menu.onLoad(newSession)
            }
        }
        return newSession
    }

    /**
     * Opens [loadingMenu] immediately, runs [loader] inside the loading session's coroutine scope
     * (e.g., to query a database), and transitions seamlessly to the returned [Menu] ONLY if the
     * player has not closed the menu or switched to another menu in the meantime.
     *
     * @param timeoutMs Optional timeout in milliseconds for [loader]. If exceeded, [onTimeout]
     * is invoked on the active loading session instead of hanging indefinitely.
     */
    fun openAsync(
        player: Player,
        loadingMenu: Menu,
        timeoutMs: Long? = null,
        onTimeout: (MenuSession.() -> Unit)? = null,
        dispatcher: CoroutineDispatcher = defaultDispatcher,
        loader: suspend MenuSession.() -> Menu?
    ): MenuSession {
        require(timeoutMs == null || timeoutMs > 0L) { "timeoutMs must be positive, got $timeoutMs" }
        val loadingSession = open(player, loadingMenu)
        loadingSession.launch(dispatcher) {
            val loadedMenu = if (timeoutMs != null) {
                try {
                    withTimeout(timeoutMs) { loader() }
                } catch (_: TimeoutCancellationException) {
                    if (isActive) {
                        onTimeout?.invoke(this)
                    }
                    return@launch
                }
            } else {
                loader()
            } ?: return@launch

            replaceMenu(loadedMenu)
        }
        return loadingSession
    }

    /**
     * Atomically replaces [expectedSession] with [newMenu] if and only if [expectedSession]
     * is still the active session for its player.
     */
    internal fun replaceSession(expectedSession: MenuSession, newMenu: Menu): MenuSession? {
        if (!expectedSession.isActive) return null
        val playerUuid = expectedSession.playerUuid
        val player = transport.getPlayer(playerUuid) ?: return null

        val newWindowId = windowIdAllocator.next(playerUuid)
        val newSession = MenuSession(
            sessionId = sessionIdGenerator.incrementAndGet(),
            playerUuid = playerUuid,
            menu = newMenu,
            initialWindowId = newWindowId,
            service = this,
            transport = transport,
            defaultDispatcher = defaultDispatcher,
            exceptionHandler = exceptionHandler
        )

        val replaced = sessions.replace(playerUuid, expectedSession, newSession)
        if (!replaced) {
            newSession.invalidate(sendClosePacket = false, syncPlayerInventory = false)
            return null
        }

        expectedSession.invalidate(sendClosePacket = false, syncPlayerInventory = false)
        newSession.openInitial(player)
        runCatching { newMenu.onOpen(newSession) }
        newSession.scope.launch(defaultDispatcher) {
            if (newSession.isActive) {
                newMenu.onLoad(newSession)
            }
        }
        return newSession
    }

    internal fun pushMenu(currentSession: MenuSession, childMenu: Menu): MenuSession? {
        if (!currentSession.isActive) return null
        val playerUuid = currentSession.playerUuid
        val stack = navigationStacks.computeIfAbsent(playerUuid) { ArrayDeque() }
        synchronized(stack) {
            // Avoid cycles: if childMenu is already in the stack, trim back to it
            val existingIndex = stack.indexOfFirst { it === childMenu }
            if (existingIndex >= 0) {
                while (stack.size > existingIndex) {
                    stack.removeLast()
                }
            } else {
                stack.addLast(currentSession.menu)
                while (stack.size > maxNavigationDepth) {
                    stack.removeFirst()
                }
            }
        }
        val replaced = replaceSession(currentSession, childMenu)
        if (replaced == null) {
            synchronized(stack) {
                if (stack.lastOrNull() === currentSession.menu) {
                    stack.removeLast()
                }
            }
        }
        return replaced
    }

    internal fun goBack(currentSession: MenuSession): MenuSession? {
        if (!currentSession.isActive) return null
        val stack = navigationStacks[currentSession.playerUuid] ?: return null
        val previousMenu = synchronized(stack) {
            if (stack.isEmpty()) null else stack.removeLast()
        } ?: return null
        return replaceSession(currentSession, previousMenu)
    }

    internal fun canGoBack(playerUuid: UUID): Boolean {
        val stack = navigationStacks[playerUuid] ?: return false
        return synchronized(stack) { stack.isNotEmpty() }
    }

    internal fun navigationDepth(playerUuid: UUID): Int {
        val stack = navigationStacks[playerUuid] ?: return 0
        return synchronized(stack) { stack.size }
    }

    internal fun getCachedMenu(playerUuid: UUID, key: String): Menu? =
        cachedMenus[playerUuid]?.get(key)

    internal fun cacheMenu(playerUuid: UUID, key: String, menu: Menu) {
        cachedMenus.computeIfAbsent(playerUuid) { ConcurrentHashMap() }[key] = menu
    }

    internal fun invalidateCachedMenu(playerUuid: UUID, key: String) {
        cachedMenus[playerUuid]?.remove(key)
    }

    internal fun clearCachedMenus(playerUuid: UUID) {
        cachedMenus.remove(playerUuid)
    }

    internal fun pushMenuCached(
        currentSession: MenuSession,
        key: String,
        loadingMenu: Menu,
        timeoutMs: Long,
        onTimeout: ((MenuSession) -> Unit)?,
        onCachedHit: ((Menu) -> Unit)?,
        loader: suspend MenuSession.() -> Menu
    ): MenuSession? {
        if (!currentSession.isActive) return null
        val playerUuid = currentSession.playerUuid
        val cached = getCachedMenu(playerUuid, key)
        if (cached != null) {
            onCachedHit?.invoke(cached)
            return pushMenu(currentSession, cached)
        }

        val loadingSession = pushMenu(currentSession, loadingMenu) ?: return null
        loadingSession.launch(defaultDispatcher) {
            val loadedMenu = try {
                if (timeoutMs > 0) {
                    withTimeout(timeoutMs) { loader(loadingSession) }
                } else {
                    loader(loadingSession)
                }
            } catch (_: TimeoutCancellationException) {
                if (loadingSession.isActive) {
                    onTimeout?.invoke(loadingSession)
                }
                return@launch
            }

            if (loadingSession.isActive) {
                cacheMenu(playerUuid, key, loadedMenu)
                loadingSession.replaceMenu(loadedMenu)
            }
        }
        return loadingSession
    }

    private fun clearNavigationStack(playerUuid: UUID) {
        navigationStacks.remove(playerUuid)
        cachedMenus.remove(playerUuid)
    }

    fun getSession(player: Player): MenuSession? = getSession(player.uniqueId)

    fun getSession(playerUuid: UUID): MenuSession? = sessions[playerUuid]?.takeIf { it.isActive }

    fun getMenu(player: Player): Menu? = getSession(player)?.menu

    fun close(player: Player) {
        val session = sessions[player.uniqueId] ?: return
        closeSession(session, sendClosePacket = true, syncPlayerInventory = true)
    }

    fun closeAll() {
        val snapshot = sessions.values.toList()
        for (session in snapshot) {
            closeSession(session, sendClosePacket = true, syncPlayerInventory = true)
        }
        sessions.clear()
    }

    internal fun allocateWindowId(playerUuid: UUID): Int = windowIdAllocator.next(playerUuid)

    internal fun closeSession(
        session: MenuSession,
        sendClosePacket: Boolean,
        syncPlayerInventory: Boolean
    ) {
        if (sessions.remove(session.playerUuid, session)) {
            clearNavigationStack(session.playerUuid)
        }
        session.invalidate(sendClosePacket = sendClosePacket, syncPlayerInventory = syncPlayerInventory)
    }

    /**
     * Called when the client sends `CLOSE_WINDOW`. Only closes the session if [windowId]
     * matches the currently active session's `windowId` (ignoring stale close packets).
     */
    internal fun onClientCloseWindow(playerUuid: UUID, windowId: Int) {
        val session = sessions[playerUuid] ?: return
        if (session.windowId != windowId) return
        closeSession(session, sendClosePacket = false, syncPlayerInventory = true)
    }

    /**
     * Called when the server/another plugin opens or closes a container window, or the player
     * quits / dies / changes worlds.
     */
    internal fun onExternalClose(playerUuid: UUID, clearPlayerState: Boolean = false) {
        val session = sessions.remove(playerUuid)
        clearNavigationStack(playerUuid)
        val shouldRestoreInventory = !clearPlayerState &&
            session != null &&
            (session.menu.hidePlayerInventory || session.menu.type.isExtendedPlayerInventory)
        session?.invalidate(sendClosePacket = false, syncPlayerInventory = shouldRestoreInventory)
        if (clearPlayerState) {
            windowIdAllocator.clear(playerUuid)
            cooldownTracker.clearPlayer(playerUuid)
        }
    }

    internal fun handleClientClick(player: Player, packet: WrapperPlayClientClickWindow): Boolean {
        val session = sessions[player.uniqueId] ?: return false
        if (!session.isActive || packet.windowId != session.windowId) {
            return false
        }

        val menu = session.menu
        val clickData = ClickClassifier.classify(packet)

        // When player bottom inventory interaction is disabled (default),
        // intercept ALL clicks in this window cleanly and resync full container state.
        if (!menu.allowPlayerInventory) {
            if (clickData.clickType == ClickType.DRAG_START || clickData.clickType == ClickType.DRAG_ADD) {
                return true
            }
            val slot = packet.slot
            session.resync()
            if (menu.type.containsSlot(slot)) {
                dispatchButtonClick(session, player, clickData, slot)
            }
            return true
        }

        // Player bottom inventory interaction is explicitly enabled
        if (clickData.clickType == ClickType.DRAG_START || clickData.clickType == ClickType.DRAG_ADD) {
            session.addDrag(packet, clickData.clickType)
            return true
        }

        if (isMenuClick(packet, clickData.clickType, menu)) {
            if (clickData.clickType == ClickType.DRAG_END) {
                session.clearDrags()
            }
            session.resync()
            if (menu.type.containsSlot(packet.slot)) {
                dispatchButtonClick(session, player, clickData, packet.slot)
            }
        } else {
            forwardBottomInventoryClick(session, player, packet, clickData)
        }
        return true
    }

    private fun isMenuClick(
        packet: WrapperPlayClientClickWindow,
        clickType: ClickType,
        menu: Menu
    ): Boolean {
        val type = menu.type
        return when (clickType) {
            ClickType.SHIFT_CLICK -> true
            ClickType.PICKUP, ClickType.PLACE, ClickType.SWAP, ClickType.CLONE, ClickType.THROW ->
                type.containsSlot(packet.slot)
            ClickType.DRAG_END, ClickType.PICKUP_ALL ->
                type.containsSlot(packet.slot) ||
                    packet.slots.orElse(emptyMap()).keys.any { type.containsSlot(it) }
            else -> false
        }
    }

    private fun forwardBottomInventoryClick(
        session: MenuSession,
        player: Player,
        packet: WrapperPlayClientClickWindow,
        clickData: ClickData
    ) {
        updateCarriedItem(session, packet.carriedItemStack, clickData.clickType)

        if (clickData.clickType == ClickType.DRAG_END) {
            val baseSize = session.menu.type.baseSize
            for (drag in session.drainDrags()) {
                val adjustedSlot = if (drag.clickType == ClickType.DRAG_START) {
                    drag.packet.slot
                } else {
                    InventorySnapshot.mapMenuSlotToPlayerWindowSlot(drag.packet.slot, baseSize)
                }
                val dragPacket = WrapperPlayClientClickWindow(
                    0,
                    drag.packet.stateId,
                    adjustedSlot,
                    drag.packet.button,
                    drag.packet.actionNumber,
                    drag.packet.windowClickType,
                    Optional.of(mutableMapOf()),
                    drag.packet.carriedItemStack
                )
                transport.receivePacketSilently(player, dragPacket)
            }
        }

        val baseSize = session.menu.type.baseSize
        val adjustedSlot = if (packet.slot == -999) {
            -999
        } else {
            InventorySnapshot.mapMenuSlotToPlayerWindowSlot(packet.slot, baseSize)
        }
        val adjustedSlots = HashMap<Int, ItemStack>()
        for ((slot, item) in packet.slots.orElse(emptyMap())) {
            val mapped = InventorySnapshot.mapMenuSlotToPlayerWindowSlot(slot, baseSize)
            if (mapped >= 0) {
                adjustedSlots[mapped] = item
            }
        }

        val adjusted = WrapperPlayClientClickWindow(
            0,
            packet.stateId,
            adjustedSlot,
            packet.button,
            packet.actionNumber,
            packet.windowClickType,
            Optional.of(adjustedSlots),
            packet.carriedItemStack
        )
        transport.receivePacketSilently(player, adjusted)
    }

    private fun updateCarriedItem(session: MenuSession, item: ItemStack?, clickType: ClickType) {
        if (item == null || item === ItemStack.EMPTY || item.isEmpty || item.type == ItemTypes.AIR) {
            session.carriedItem = null
            return
        }
        when (clickType) {
            ClickType.PICKUP, ClickType.PICKUP_ALL, ClickType.DRAG_START, ClickType.DRAG_END -> {
                session.carriedItem = item
            }
            else -> session.carriedItem = null
        }
    }

    private fun dispatchButtonClick(
        session: MenuSession,
        player: Player,
        clickData: ClickData,
        slot: Int
    ) {
        val button = session.getButton(slot) ?: return
        if (!button.hasAction && !button.cooldown.isEnabled && !session.menu.cooldown.isEnabled) {
            return
        }

        val decision = cooldownTracker.checkAndRecord(
            playerUuid = player.uniqueId,
            menuKey = session.menu,
            menuPolicy = session.menu.cooldown,
            buttonKey = button,
            buttonPolicy = button.cooldown
        )

        val context = ClickContext(
            session = session,
            player = player,
            buttonType = clickData.buttonType,
            clickType = clickData.clickType,
            slot = slot,
            menu = session.menu,
            carriedItem = session.carriedItem
        )

        when (decision) {
            CooldownDecision.Frozen -> return
            is CooldownDecision.Reject -> {
                val callback = decision.callback ?: return
                runHandlerOnThread(session, button.executionThread ?: session.menu.clickThread) {
                    callback(context)
                }
            }
            CooldownDecision.Allow -> {
                executeButtonActions(session, player, button, context)
            }
        }
    }

    private fun executeButtonActions(
        session: MenuSession,
        player: Player,
        button: Button,
        context: ClickContext
    ) {
        button.onClick?.let { handler ->
            runHandlerOnThread(session, button.executionThread ?: session.menu.clickThread) {
                handler(context)
            }
        }
        button.onSuspendClick?.let { suspendHandler ->
            session.scope.launch(defaultDispatcher) {
                if (session.isActive) {
                    context.suspendHandler()
                }
            }
        }
        for (cmd in button.consoleCommands) {
            transport.dispatchConsoleCommand(cmd.replace("%player%", player.name))
        }
        for (cmd in button.playerCommands) {
            transport.dispatchPlayerCommand(player, cmd.replace("%player%", player.name))
        }
    }

    private fun runHandlerOnThread(
        session: MenuSession,
        thread: ClickExecutionThread,
        action: () -> Unit
    ) {
        when (thread) {
            ClickExecutionThread.MAIN_THREAD -> transport.runOnMainThread {
                if (session.isActive) action()
            }
            ClickExecutionThread.ASYNC -> session.scope.launch(defaultDispatcher) {
                if (session.isActive) action()
            }
            ClickExecutionThread.NETTY -> {
                if (session.isActive) action()
            }
        }
    }

    companion object {
        const val DEFAULT_MAX_NAVIGATION_DEPTH = 10
    }
}
