package net.craftoriya.packetuxui

import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import com.github.retrooper.packetevents.wrapper.PacketWrapper
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow.WindowClickType
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCloseWindow
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.craftoriya.packetuxui.button.ButtonBuilder
import net.craftoriya.packetuxui.menu.SimpleMenu
import net.craftoriya.packetuxui.protocol.InventorySnapshot
import net.craftoriya.packetuxui.service.MenuService
import net.craftoriya.packetuxui.session.PacketTransport
import net.craftoriya.packetuxui.types.ClickExecutionThread
import net.craftoriya.packetuxui.types.InventoryType
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy
import java.util.Optional
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class MenuSessionAndServiceTest {

    init {
        TestPacketEvents.ensureInitialized()
    }

    private class FakeTransport(private val players: Map<UUID, Player>) : PacketTransport {
        val sentPackets = CopyOnWriteArrayList<PacketWrapper<*>>()
        val inventorySyncCount = AtomicInteger(0)

        override fun getPlayer(uuid: UUID): Player? = players[uuid]

        override fun sendPacketSilently(player: Player, wrapper: PacketWrapper<*>) {
            sentPackets.add(wrapper)
        }

        override fun receivePacketSilently(player: Player, wrapper: PacketWrapper<*>) {}

        override fun getPlayerBottomInventory(player: Player): List<ItemStack> {
            return List(InventorySnapshot.PLAYER_BOTTOM_SLOTS) { ItemStack.EMPTY }
        }

        override fun runOnMainThread(task: () -> Unit) = task()

        override fun dispatchConsoleCommand(command: String) {}

        override fun dispatchPlayerCommand(player: Player, command: String) {}

        override fun syncPlayerInventoryOnMainThread(playerUuid: UUID) {
            inventorySyncCount.incrementAndGet()
        }
    }

    private fun fakePlayer(uuid: UUID = UUID.randomUUID(), name: String = "Tester"): Player {
        return Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getUniqueId" -> uuid
                "getName" -> name
                "isOnline" -> true
                "hashCode" -> uuid.hashCode()
                "equals" -> false
                "toString" -> "FakePlayer($name)"
                else -> null
            }
        } as Player
    }

    @Test
    fun `open sends dynamic windowId and full menu plus 36 player inventory slots`() = runTest {
        val player = fakePlayer()
        val transport = FakeTransport(mapOf(player.uniqueId to player))
        val service = MenuService(transport = transport, defaultDispatcher = StandardTestDispatcher(testScheduler))

        val menu = SimpleMenu(Component.text("Test"), InventoryType.GENERIC9X3)
        val session = service.open(player, menu)
        advanceUntilIdle()

        assertTrue(session.isActive)
        assertTrue(session.windowId in 1..100)
        assertEquals(2, transport.sentPackets.size)

        val openPacket = transport.sentPackets[0] as WrapperPlayServerOpenWindow
        val itemsPacket = transport.sentPackets[1] as WrapperPlayServerWindowItems
        assertEquals(session.windowId, openPacket.containerId)
        assertEquals(session.windowId, itemsPacket.windowId)
        assertEquals(1, itemsPacket.stateId)
        assertEquals(27 + InventorySnapshot.PLAYER_BOTTOM_SLOTS, itemsPacket.items.size)
    }

    @Test
    fun `stale close and click packets with old windowId are ignored after menu switch`() = runTest {
        val player = fakePlayer()
        val transport = FakeTransport(mapOf(player.uniqueId to player))
        val service = MenuService(transport = transport, defaultDispatcher = StandardTestDispatcher(testScheduler))

        val clicksOnMenuB = AtomicInteger(0)
        val menuA = SimpleMenu(Component.text("Menu A"), InventoryType.GENERIC9X3)
        val menuB = SimpleMenu(
            title = Component.text("Menu B"),
            type = InventoryType.GENERIC9X3,
            staticButtons = mapOf(
                0 to ButtonBuilder()
                    .item(ItemStack.builder().type(ItemTypes.DIAMOND).build())
                    .click { clicksOnMenuB.incrementAndGet() }
                    .build()
            ),
            clickThread = ClickExecutionThread.NETTY
        )

        val sessionA = service.open(player, menuA)
        val sessionB = service.open(player, menuB)
        advanceUntilIdle()

        assertFalse(sessionA.isActive)
        assertTrue(sessionB.isActive)
        assertNotEquals(sessionA.windowId, sessionB.windowId)

        // Delayed CLOSE_WINDOW from Menu A must NOT close Menu B
        service.onClientCloseWindow(player.uniqueId, sessionA.windowId)
        assertTrue(sessionB.isActive)
        assertEquals(sessionB, service.getSession(player))

        // Delayed CLICK_WINDOW from Menu A must NOT trigger Menu B's button
        val staleClick = WrapperPlayClientClickWindow(
            sessionA.windowId, Optional.of(1), 0, 0, Optional.of(0), WindowClickType.PICKUP, Optional.empty(), ItemStack.EMPTY
        )
        assertFalse(service.handleClientClick(player, staleClick))
        assertEquals(0, clicksOnMenuB.get())

        // Valid click on Menu B works
        val validClick = WrapperPlayClientClickWindow(
            sessionB.windowId, Optional.of(1), 0, 0, Optional.of(0), WindowClickType.PICKUP, Optional.empty(), ItemStack.EMPTY
        )
        assertTrue(service.handleClientClick(player, validClick))
        assertEquals(1, clicksOnMenuB.get())
    }

    @Test
    fun `openAsync cancels DB loader and never reopens menu if player closes loading screen`() = runTest {
        val player = fakePlayer()
        val transport = FakeTransport(mapOf(player.uniqueId to player))
        val dispatcher = StandardTestDispatcher(testScheduler)
        val service = MenuService(transport = transport, defaultDispatcher = dispatcher)

        val loaderCompleted = CompletableDeferred<Boolean>()
        val loadingSession = service.openAsync(
            player = player,
            loadingMenu = SimpleMenu(Component.text("Loading..."), InventoryType.GENERIC9X6),
            dispatcher = dispatcher
        ) {
            try {
                delay(500)
                loaderCompleted.complete(true)
                SimpleMenu(Component.text("Loaded!"), InventoryType.GENERIC9X6)
            } finally {
                if (!loaderCompleted.isCompleted) {
                    loaderCompleted.complete(false)
                }
            }
        }

        advanceTimeBy(100)
        // Player closes the loading screen before DB returns
        service.onClientCloseWindow(player.uniqueId, loadingSession.windowId)
        assertFalse(loadingSession.isActive)
        assertNull(service.getSession(player))

        advanceUntilIdle()
        // Loader was cancelled and never reopened the menu
        assertFalse(loaderCompleted.await())
        assertNull(service.getSession(player))
    }

    @Test
    fun `mutations on closed session are no-ops and stateId increases monotonically`() = runTest {
        val player = fakePlayer()
        val transport = FakeTransport(mapOf(player.uniqueId to player))
        val service = MenuService(transport = transport, defaultDispatcher = StandardTestDispatcher(testScheduler))

        val session = service.open(player, SimpleMenu(Component.text("Initial"), InventoryType.GENERIC9X3))
        advanceUntilIdle()

        val stone = ItemStack.builder().type(ItemTypes.STONE).build()
        assertTrue(session.updateItem(0, stone))
        assertTrue(session.updateItem(1, stone))

        val slotPacket1 = transport.sentPackets[2] as WrapperPlayServerSetSlot
        val slotPacket2 = transport.sentPackets[3] as WrapperPlayServerSetSlot
        assertTrue(slotPacket2.stateId > slotPacket1.stateId)

        session.close()
        assertFalse(session.isActive)
        assertTrue(transport.sentPackets.last() is WrapperPlayServerCloseWindow)
        assertEquals(1, transport.inventorySyncCount.get())

        val packetCountAfterClose = transport.sentPackets.size
        assertFalse(session.updateItem(2, stone))
        assertFalse(session.redraw())
        assertFalse(session.setTitle(Component.text("Ghost")))
        assertNull(session.replaceMenu(SimpleMenu(Component.text("Ghost 2"), InventoryType.GENERIC9X3)))
        assertEquals(packetCountAfterClose, transport.sentPackets.size)
    }

    @Test
    fun `openAsync triggers onTimeout when loader exceeds timeoutMs`() = runTest {
        val player = fakePlayer()
        val transport = FakeTransport(mapOf(player.uniqueId to player))
        val dispatcher = StandardTestDispatcher(testScheduler)
        val service = MenuService(transport = transport, defaultDispatcher = dispatcher)

        val timedOut = AtomicInteger(0)
        val loadingSession = service.openAsync(
            player = player,
            loadingMenu = SimpleMenu(Component.text("Loading..."), InventoryType.GENERIC9X3),
            timeoutMs = 1_000L,
            onTimeout = { timedOut.incrementAndGet() },
            dispatcher = dispatcher
        ) {
            delay(5_000L)
            SimpleMenu(Component.text("Too late"), InventoryType.GENERIC9X3)
        }

        advanceTimeBy(1_500L)
        advanceUntilIdle()

        assertEquals(1, timedOut.get())
        // Still on loading session, never replaced by the timed-out menu
        assertEquals(loadingSession, service.getSession(player))
        assertEquals(Component.text("Loading..."), service.getMenu(player)?.title)
    }

    @Test
    fun `extended CUSTOM9X7 and CUSTOM9X10 menus always emit 90 protocol slots and restore inventory on close`() = runTest {
        val player = fakePlayer()
        val transport = FakeTransport(mapOf(player.uniqueId to player))
        val service = MenuService(transport = transport, defaultDispatcher = StandardTestDispatcher(testScheduler))

        val diamond = ItemStack.builder().type(ItemTypes.DIAMOND).build()
        val menu9x7 = SimpleMenu(
            title = Component.text("9x7"),
            type = InventoryType.CUSTOM9X7,
            staticButtons = mapOf(62 to ButtonBuilder().item(diamond).build())
        )
        val session7 = service.open(player, menu9x7)
        advanceUntilIdle()

        val items7 = transport.sentPackets.filterIsInstance<WrapperPlayServerWindowItems>().last()
        assertEquals(90, items7.items.size)
        assertEquals(ItemTypes.DIAMOND, items7.items[62].type)
        // Remaining 27 player slots are hidden (EMPTY) by default for extended menus
        assertEquals(ItemStack.EMPTY, items7.items[89])

        val menu9x10 = SimpleMenu(
            title = Component.text("9x10"),
            type = InventoryType.CUSTOM9X10,
            staticButtons = mapOf(89 to ButtonBuilder().item(diamond).build())
        )
        val session10 = service.open(player, menu9x10)
        advanceUntilIdle()

        val items10 = transport.sentPackets.filterIsInstance<WrapperPlayServerWindowItems>().last()
        assertEquals(90, items10.items.size)
        assertEquals(ItemTypes.DIAMOND, items10.items[89].type)

        session10.close()
        assertFalse(session7.isActive)
        assertFalse(session10.isActive)
        assertEquals(1, transport.inventorySyncCount.get())
    }

    @Test
    fun `pushMenu and goBack preserve menu instance, re-run onLoad, and clear stack on close`() = runTest {
        val player = fakePlayer()
        val transport = FakeTransport(mapOf(player.uniqueId to player))
        val dispatcher = StandardTestDispatcher(testScheduler)
        val service = MenuService(transport = transport, defaultDispatcher = dispatcher, maxNavigationDepth = 2)

        val loadCount = AtomicInteger(0)
        val rootMenu = object : SimpleMenu(Component.text("Root"), InventoryType.GENERIC9X3) {
            override suspend fun onLoad(session: net.craftoriya.packetuxui.session.MenuSession) {
                loadCount.incrementAndGet()
            }
        }
        val child1 = SimpleMenu(Component.text("Child 1"), InventoryType.GENERIC9X3)
        val child2 = SimpleMenu(Component.text("Child 2"), InventoryType.GENERIC9X3)

        val s0 = service.open(player, rootMenu)
        advanceUntilIdle()
        assertEquals(1, loadCount.get())
        assertFalse(s0.canGoBack)

        val s1 = s0.pushMenu(child1)!!
        advanceUntilIdle()
        assertTrue(s1.canGoBack)
        assertEquals(1, s1.navigationDepth)

        val s2 = s1.pushMenu(child2)!!
        advanceUntilIdle()
        assertEquals(2, s2.navigationDepth)

        // Go back Child 2 -> Child 1 -> Root
        val backToChild1 = s2.goBack()!!
        advanceUntilIdle()
        assertEquals(child1, backToChild1.menu)
        assertEquals(1, backToChild1.navigationDepth)

        val backToRoot = backToChild1.goBack()!!
        advanceUntilIdle()
        assertEquals(rootMenu, backToRoot.menu)
        assertFalse(backToRoot.canGoBack)
        // onLoad ran again in background (Stale-While-Revalidate)
        assertEquals(2, loadCount.get())

        // Closing clears navigation stack
        val pushed = backToRoot.pushMenu(child1)!!
        pushed.close()
        assertFalse(pushed.canGoBack)
    }

    @Test
    fun `smart diff redraw emits zero packets when unchanged and SetSlot for single changed slot`() = runTest {
        val player = fakePlayer()
        val transport = FakeTransport(mapOf(player.uniqueId to player))
        val service = MenuService(transport = transport, defaultDispatcher = StandardTestDispatcher(testScheduler))

        var dynamicItem = ItemStack.builder().type(ItemTypes.IRON_INGOT).build()
        val menu = object : net.craftoriya.packetuxui.menu.Menu(Component.text("Diff"), InventoryType.GENERIC9X3) {
            override fun render(canvas: net.craftoriya.packetuxui.menu.MenuCanvas) {
                canvas[4] = ButtonBuilder().item(dynamicItem).build()
            }
        }

        val session = service.open(player, menu)
        advanceUntilIdle()
        val countAfterOpen = transport.sentPackets.size

        // Redraw with no changes -> 0 packets
        assertTrue(session.redraw())
        assertEquals(countAfterOpen, transport.sentPackets.size)

        // setTitle with identical title -> 0 packets
        assertTrue(session.setTitle(Component.text("Diff")))
        assertEquals(countAfterOpen, transport.sentPackets.size)

        // Change 1 slot -> emits exactly 1 SetSlot packet (not full WindowItems)
        dynamicItem = ItemStack.builder().type(ItemTypes.GOLD_INGOT).build()
        assertTrue(session.redraw())
        assertEquals(countAfterOpen + 1, transport.sentPackets.size)
        val diffPacket = transport.sentPackets.last() as WrapperPlayServerSetSlot
        assertEquals(4, diffPacket.slot)
        assertEquals(ItemTypes.GOLD_INGOT, diffPacket.item.type)
    }
}
