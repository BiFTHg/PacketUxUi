package net.craftoriya.packetuxui.session

import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCloseWindow
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import net.craftoriya.packetuxui.button.Button
import net.craftoriya.packetuxui.menu.Menu
import net.craftoriya.packetuxui.menu.MenuCanvas
import net.craftoriya.packetuxui.protocol.InventorySnapshot
import net.craftoriya.packetuxui.service.MenuService
import net.craftoriya.packetuxui.types.ClickType
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Represents a single active viewing session of a [Menu] for a specific player.
 *
 * Every mutation ([redraw], [updateItem], [updateButton], [updateButtons], [setTitle],
 * [replaceMenu]) is guarded by [isActive] and a session-local [ReentrantLock],
 * guaranteeing:
 * - No cross-menu corruption when async DB queries finish late.
 * - Strict monotonic `stateId` ordering across packets.
 * - Automatic cancellation of all session-scoped coroutines on close or menu switch.
 */
class MenuSession internal constructor(
    val sessionId: Long,
    val playerUuid: UUID,
    val menu: Menu,
    initialWindowId: Int,
    private val service: MenuService,
    private val transport: PacketTransport,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.IO,
    exceptionHandler: CoroutineExceptionHandler? = null
) {
    internal data class DragEntry(
        val packet: WrapperPlayClientClickWindow,
        val clickType: ClickType
    )

    private val lock = ReentrantLock()
    private val active = AtomicBoolean(true)
    private val stateIdCounter = AtomicInteger(0)

    @Volatile
    var windowId: Int = initialWindowId
        private set

    private var buttons: Map<Int, Button> = emptyMap()
    private val persistentButtons = HashMap<Int, Button>()
    private var topItems: MutableList<ItemStack> = MutableList(menu.type.size) { ItemStack.EMPTY }

    @Volatile
    internal var carriedItem: ItemStack? = null

    private val accumulatedDrags = ArrayList<DragEntry>()

    private val job = SupervisorJob()

    /**
     * Coroutine scope bound to this session's lifetime.
     * Cancelled automatically when the session closes, switches menus, or the player disconnects.
     */
    val scope: CoroutineScope = CoroutineScope(
        job + defaultDispatcher + (exceptionHandler ?: CoroutineExceptionHandler { _, throwable ->
            throwable.printStackTrace()
        })
    )

    val isActive: Boolean
        get() = active.get()

    val currentStateId: Int
        get() = stateIdCounter.get()

    val player: Player?
        get() = transport.getPlayer(playerUuid)

    /**
     * Returns an immutable snapshot of the currently rendered buttons.
     */
    fun getButtons(): Map<Int, Button> = lock.withLock { HashMap(buttons) }

    fun getButton(slot: Int): Button? = lock.withLock { buttons[slot] }

    /**
     * Launches an async task (e.g., database query) bound to this session's lifecycle.
     * Automatically cancelled if the player closes or switches away from this menu.
     */
    fun launch(
        dispatcher: CoroutineDispatcher = defaultDispatcher,
        block: suspend MenuSession.() -> Unit
    ): Job = scope.launch(dispatcher) {
        if (isActive) {
            block()
        }
    }

    /**
     * Atomically transitions this session to [newMenu] ONLY if this session is still active.
     * Preserves the existing navigation back-stack (unlike [MenuService.open] which starts a fresh root).
     * If the player already closed the menu or opened another one, returns `null` (no-op).
     */
    fun replaceMenu(newMenu: Menu): MenuSession? = service.replaceSession(this, newMenu)

    /**
     * Pushes the current [menu] onto the player's navigation back-stack and opens [childMenu].
     * Calling [goBack] from the child session will instantly return to this [menu] instance
     * (preserving its page/tab state) and re-run [Menu.onLoad] in the background to refresh data.
     */
    fun pushMenu(childMenu: Menu): MenuSession? = service.pushMenu(this, childMenu)

    /**
     * Pushes a child menu identified by [key] onto the navigation stack, caching the loaded [Menu]
     * for the lifetime of the player's current menu interaction (cleared automatically on close).
     *
     * - On cache hit: invokes [onCachedHit] (e.g. to switch tabs) and opens the cached [Menu] immediately at 0ms.
     * - On cache miss: pushes [loadingMenu], runs [loader] asynchronously, caches the result, and replaces the screen.
     */
    fun pushMenuCached(
        key: String,
        loadingMenu: Menu,
        timeoutMs: Long = 10_000L,
        onTimeout: ((MenuSession) -> Unit)? = null,
        onCachedHit: ((Menu) -> Unit)? = null,
        loader: suspend MenuSession.() -> Menu
    ): MenuSession? = service.pushMenuCached(this, key, loadingMenu, timeoutMs, onTimeout, onCachedHit, loader)

    fun getCachedMenu(key: String): Menu? =
        if (isActive) service.getCachedMenu(playerUuid, key) else null

    fun cacheMenu(key: String, menu: Menu) {
        if (isActive) service.cacheMenu(playerUuid, key, menu)
    }

    fun invalidateCachedMenu(key: String) {
        service.invalidateCachedMenu(playerUuid, key)
    }

    fun clearCachedMenus() {
        service.clearCachedMenus(playerUuid)
    }

    /**
     * Pops the previous [Menu] from the navigation back-stack and opens it seamlessly.
     * Returns `null` if the back-stack is empty or this session is no longer active.
     */
    fun goBack(): MenuSession? = service.goBack(this)

    val canGoBack: Boolean
        get() = isActive && service.canGoBack(playerUuid)

    val navigationDepth: Int
        get() = if (isActive) service.navigationDepth(playerUuid) else 0

    /**
     * Closes this menu session for the player and sends a `CloseWindow` packet.
     */
    fun close() {
        service.closeSession(this, sendClosePacket = true, syncPlayerInventory = true)
    }

    /**
     * Re-renders [menu] into a fresh [MenuCanvas] and pushes only the changed slots
     * (smart diff: 0 packets if nothing changed, `SetSlot` if <= 4 slots changed,
     * full `WindowItems` if > 4 slots changed or [forceFullSync] is `true`).
     * Returns `false` if the session is no longer active.
     */
    fun redraw(forceFullSync: Boolean = false): Boolean = lock.withLock {
        if (!active.get()) return false
        val targetPlayer = transport.getPlayer(playerUuid) ?: return false

        val previousItems = ArrayList(topItems)
        renderIntoStateLocked()

        if (forceFullSync) {
            sendFullWindowItemsLocked(targetPlayer)
            return true
        }

        val changedSlots = ArrayList<Int>()
        for (i in 0 until topItems.size) {
            if (previousItems[i] != topItems[i]) {
                changedSlots.add(i)
            }
        }

        when {
            changedSlots.isEmpty() -> Unit // Nothing visually changed — emit zero packets
            changedSlots.size <= SINGLE_SLOT_THRESHOLD -> {
                for (slot in changedSlots) {
                    val nextState = stateIdCounter.incrementAndGet()
                    transport.sendPacketSilently(
                        targetPlayer,
                        WrapperPlayServerSetSlot(windowId, nextState, slot, topItems[slot])
                    )
                }
            }
            else -> sendFullWindowItemsLocked(targetPlayer)
        }
        true
    }

    /**
     * Updates the menu title by reopening the container with a fresh `windowId` and
     * immediately sending the current items. Preserves the active session & coroutine scope.
     * If [newTitle] equals the current title, does nothing (zero packets sent).
     */
    fun setTitle(newTitle: Component): Boolean = lock.withLock {
        if (!active.get()) return false
        if (menu.title == newTitle) return true
        val targetPlayer = transport.getPlayer(playerUuid) ?: return false

        menu.title = newTitle
        reopenWindowLocked(targetPlayer)
        true
    }

    /**
     * Updates the menu title AND re-renders the menu in a single atomic open + content push.
     * Ideal for tab switches that also change the menu title.
     */
    fun setTitleAndRedraw(newTitle: Component): Boolean = lock.withLock {
        if (!active.get()) return false
        val targetPlayer = transport.getPlayer(playerUuid) ?: return false

        menu.title = newTitle
        renderIntoStateLocked()
        reopenWindowLocked(targetPlayer)
        true
    }

    fun updateItem(slot: Int, item: ItemStack): Boolean = lock.withLock {
        if (!active.get()) return false
        requireSlot(slot)
        val targetPlayer = transport.getPlayer(playerUuid) ?: return false

        val mutableButtons = HashMap(buttons)
        mutableButtons[slot]?.let { existing ->
            mutableButtons[slot] = existing.copy(item = item)
        }
        buttons = mutableButtons
        topItems[slot] = item

        val nextState = stateIdCounter.incrementAndGet()
        transport.sendPacketSilently(targetPlayer, WrapperPlayServerSetSlot(windowId, nextState, slot, item))
        true
    }

    fun updateItems(newItems: Map<Int, ItemStack>): Boolean = lock.withLock {
        if (!active.get()) return false
        if (newItems.isEmpty()) return true
        newItems.keys.forEach(::requireSlot)
        val targetPlayer = transport.getPlayer(playerUuid) ?: return false

        val mutableButtons = HashMap(buttons)
        for ((slot, item) in newItems) {
            mutableButtons[slot]?.let { existing ->
                mutableButtons[slot] = existing.copy(item = item)
            }
            topItems[slot] = item
        }
        buttons = mutableButtons

        if (newItems.size <= SINGLE_SLOT_THRESHOLD) {
            for ((slot, item) in newItems) {
                val nextState = stateIdCounter.incrementAndGet()
                transport.sendPacketSilently(targetPlayer, WrapperPlayServerSetSlot(windowId, nextState, slot, item))
            }
        } else {
            sendFullWindowItemsLocked(targetPlayer)
        }
        true
    }

    /**
     * Updates a single button at [slot]. If [persistent] is `true`, the button survives
     * subsequent [redraw] calls.
     */
    fun updateButton(slot: Int, button: Button, persistent: Boolean = true): Boolean = lock.withLock {
        if (!active.get()) return false
        requireSlot(slot)
        val targetPlayer = transport.getPlayer(playerUuid) ?: return false

        val mutableButtons = HashMap(buttons)
        mutableButtons[slot] = button
        buttons = mutableButtons
        if (persistent) {
            persistentButtons[slot] = button
        }
        topItems[slot] = button.item

        val nextState = stateIdCounter.incrementAndGet()
        transport.sendPacketSilently(targetPlayer, WrapperPlayServerSetSlot(windowId, nextState, slot, button.item))
        true
    }

    /**
     * Updates multiple buttons in one atomic packet.
     *
     * @param merge When `true` (default), merges [newButtons] into the existing button map.
     * When `false`, replaces all non-persistent buttons with [newButtons].
     */
    fun updateButtons(
        newButtons: Map<Int, Button>,
        merge: Boolean = true,
        persistent: Boolean = false
    ): Boolean = lock.withLock {
        if (!active.get()) return false
        newButtons.keys.forEach(::requireSlot)
        val targetPlayer = transport.getPlayer(playerUuid) ?: return false

        val nextButtons = if (merge) HashMap(buttons) else HashMap<Int, Button>()
        nextButtons.putAll(newButtons)
        if (persistent) {
            persistentButtons.putAll(newButtons)
        } else if (!merge) {
            nextButtons.putAll(persistentButtons)
        }
        buttons = nextButtons
        rebuildTopItemsLocked()
        sendFullWindowItemsLocked(targetPlayer)
        true
    }

    fun clearPersistentButtons() = lock.withLock {
        persistentButtons.clear()
    }

    /**
     * Sends a full `WindowItems` snapshot (menu slots + player's 36 bottom inventory slots)
     * to eliminate any client-side ghost items or cursor desyncs.
     */
    fun resync(): Boolean = lock.withLock {
        if (!active.get()) return false
        val targetPlayer = transport.getPlayer(playerUuid) ?: return false
        sendFullWindowItemsLocked(targetPlayer)
        true
    }

    internal fun openInitial(targetPlayer: Player) = lock.withLock {
        if (!active.get()) return
        renderIntoStateLocked()
        val nextState = stateIdCounter.incrementAndGet()
        transport.sendPacketSilently(
            targetPlayer,
            WrapperPlayServerOpenWindow(windowId, menu.type.id(), menu.title)
        )
        sendFullWindowItemsLocked(targetPlayer, explicitStateId = nextState)
    }

    internal fun invalidate(sendClosePacket: Boolean, syncPlayerInventory: Boolean): Boolean {
        if (!active.compareAndSet(true, false)) return false

        val closingWindowId: Int
        lock.withLock {
            closingWindowId = windowId
            carriedItem = null
            accumulatedDrags.clear()
        }

        job.cancel()
        scope.cancel("MenuSession $sessionId closed")

        if (sendClosePacket) {
            transport.getPlayer(playerUuid)?.let { target ->
                transport.sendPacketSilently(target, WrapperPlayServerCloseWindow(closingWindowId))
            }
        }
        if (syncPlayerInventory) {
            transport.syncPlayerInventoryOnMainThread(playerUuid)
        }

        runCatching { menu.onClose(this) }
        return true
    }

    internal fun addDrag(packet: WrapperPlayClientClickWindow, clickType: ClickType) = lock.withLock {
        accumulatedDrags.add(DragEntry(packet, clickType))
    }

    internal fun drainDrags(): List<DragEntry> = lock.withLock {
        if (accumulatedDrags.isEmpty()) return emptyList()
        val copy = ArrayList(accumulatedDrags)
        accumulatedDrags.clear()
        copy
    }

    internal fun clearDrags() = lock.withLock {
        accumulatedDrags.clear()
    }

    internal fun nextStateId(): Int = stateIdCounter.incrementAndGet()

    private fun renderIntoStateLocked() {
        val canvas = MenuCanvas(menu.type)
        menu.render(canvas)
        for ((slot, persistentBtn) in persistentButtons) {
            canvas[slot] = persistentBtn
        }
        buttons = canvas.snapshot()
        rebuildTopItemsLocked()
    }

    private fun rebuildTopItemsLocked() {
        val size = menu.type.size
        val next = ArrayList<ItemStack>(size)
        for (index in 0 until size) {
            next.add(buttons[index]?.item ?: ItemStack.EMPTY)
        }
        topItems = next
    }

    private fun reopenWindowLocked(targetPlayer: Player) {
        windowId = service.allocateWindowId(playerUuid)
        val nextState = stateIdCounter.incrementAndGet()
        transport.sendPacketSilently(
            targetPlayer,
            WrapperPlayServerOpenWindow(windowId, menu.type.id(), menu.title)
        )
        sendFullWindowItemsLocked(targetPlayer, explicitStateId = nextState)
    }

    private fun sendFullWindowItemsLocked(targetPlayer: Player, explicitStateId: Int? = null) {
        val stateId = explicitStateId ?: stateIdCounter.incrementAndGet()
        val overridden = menu.type.overriddenPlayerSlots
        val remainingPlayerSlots = (InventorySnapshot.PLAYER_BOTTOM_SLOTS - overridden).coerceAtLeast(0)
        val combined = ArrayList<ItemStack>(topItems.size + remainingPlayerSlots)
        combined.addAll(topItems)

        if (remainingPlayerSlots > 0) {
            if (menu.hidePlayerInventory) {
                repeat(remainingPlayerSlots) { combined.add(ItemStack.EMPTY) }
            } else {
                val bottomItems = transport.getPlayerBottomInventory(targetPlayer)
                for (i in overridden until bottomItems.size) {
                    combined.add(bottomItems[i])
                }
            }
        }

        val cursor = if (menu.allowPlayerInventory) carriedItem ?: ItemStack.EMPTY else ItemStack.EMPTY
        transport.sendPacketSilently(
            targetPlayer,
            WrapperPlayServerWindowItems(windowId, stateId, combined, cursor)
        )
    }

    private fun requireSlot(slot: Int) {
        require(menu.type.containsSlot(slot)) {
            "Slot $slot is out of range for ${menu.type} (0..${menu.type.lastIndex})"
        }
    }

    companion object {
        private const val SINGLE_SLOT_THRESHOLD = 4
    }
}
