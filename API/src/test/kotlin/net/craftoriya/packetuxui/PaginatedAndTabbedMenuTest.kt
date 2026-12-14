package net.craftoriya.packetuxui

import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import com.github.retrooper.packetevents.wrapper.PacketWrapper
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.craftoriya.packetuxui.button.ButtonBuilder
import net.craftoriya.packetuxui.menu.PaginatedMenu
import net.craftoriya.packetuxui.menu.Tab
import net.craftoriya.packetuxui.menu.TabbedPaginatedMenu
import net.craftoriya.packetuxui.protocol.InventorySnapshot
import net.craftoriya.packetuxui.service.MenuService
import net.craftoriya.packetuxui.session.PacketTransport
import net.craftoriya.packetuxui.types.InventoryType
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class PaginatedAndTabbedMenuTest {

    init {
        TestPacketEvents.ensureInitialized()
    }

    private class RecordingTransport(private val player: Player) : PacketTransport {
        val packets = CopyOnWriteArrayList<PacketWrapper<*>>()
        override fun getPlayer(uuid: UUID): Player? = if (uuid == player.uniqueId) player else null
        override fun sendPacketSilently(player: Player, wrapper: PacketWrapper<*>) { packets.add(wrapper) }
        override fun receivePacketSilently(player: Player, wrapper: PacketWrapper<*>) {}
        override fun getPlayerBottomInventory(player: Player): List<ItemStack> =
            List(InventorySnapshot.PLAYER_BOTTOM_SLOTS) { ItemStack.EMPTY }
        override fun runOnMainThread(task: () -> Unit) = task()
        override fun dispatchConsoleCommand(command: String) {}
        override fun dispatchPlayerCommand(player: Player, command: String) {}
        override fun syncPlayerInventoryOnMainThread(playerUuid: UUID) {}
    }

    private fun fakePlayer(): Player {
        val uuid = UUID.randomUUID()
        return Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getUniqueId" -> uuid
                "getName" -> "Tester"
                "isOnline" -> true
                else -> null
            }
        } as Player
    }

    @Test
    fun `paginated menu renders pages and bounds correctly`() = runTest {
        val player = fakePlayer()
        val transport = RecordingTransport(player)
        val service = MenuService(transport = transport, defaultDispatcher = StandardTestDispatcher(testScheduler))

        val items = List(5) { idx ->
            ButtonBuilder().item(ItemStack.builder().type(ItemTypes.EMERALD).amount(idx + 1).build()).build()
        }
        val arrow = ButtonBuilder().item(ItemStack.builder().type(ItemTypes.ARROW).build()).build()

        val menu = PaginatedMenu(
            title = Component.text("Pages"),
            type = InventoryType.GENERIC9X3,
            paginationButtons = items,
            paginationSlots = listOf(0, 1, 2),
            nextPageButtons = mapOf(26 to arrow),
            prevPageButtons = mapOf(18 to arrow)
        )

        val session = service.open(player, menu)
        advanceUntilIdle()

        assertEquals(2, menu.pageCount)
        assertEquals(0, menu.currentPage)
        assertEquals(1, session.getButton(0)?.item?.amount)
        assertEquals(3, session.getButton(2)?.item?.amount)
        assertNull(session.getButton(18)) // no prev button on page 0
        assertNotNull(session.getButton(26)) // next button present

        menu.nextPage(session)
        assertEquals(1, menu.currentPage)
        assertEquals(4, session.getButton(0)?.item?.amount)
        assertEquals(5, session.getButton(1)?.item?.amount)
        assertNull(session.getButton(2))
        assertNotNull(session.getButton(18)) // prev button present
        assertNull(session.getButton(26)) // no next button on last page
    }

    @Test
    fun `tabbed menu switches tabs and atomically updates title via onTabChange`() = runTest {
        val player = fakePlayer()
        val transport = RecordingTransport(player)
        val service = MenuService(transport = transport, defaultDispatcher = StandardTestDispatcher(testScheduler))

        val tab1Btn = ButtonBuilder().item(ItemStack.builder().type(ItemTypes.EMERALD_BLOCK).build()).build()
        val tab2Btn = ButtonBuilder().item(ItemStack.builder().type(ItemTypes.DIAMOND_BLOCK).build()).build()
        val emerald = ButtonBuilder().item(ItemStack.builder().type(ItemTypes.EMERALD).build()).build()
        val diamond = ButtonBuilder().item(ItemStack.builder().type(ItemTypes.DIAMOND).build()).build()

        val menu = TabbedPaginatedMenu(
            title = Component.text("Tab 1"),
            type = InventoryType.GENERIC9X3,
            tabs = mapOf(
                0 to Tab(tab1Btn, listOf(emerald)),
                1 to Tab(tab2Btn, listOf(diamond))
            ),
            paginationSlots = listOf(9, 10),
            onTabChange = { _, slot, _ -> Component.text("Tab ${slot + 1}") }
        )

        val session = service.open(player, menu)
        advanceUntilIdle()
        val initialWindowId = session.windowId
        assertEquals(ItemTypes.EMERALD, session.getButton(9)?.item?.type)

        menu.selectTab(1, session)
        assertEquals(1, menu.activeTabSlot)
        assertEquals(ItemTypes.DIAMOND, session.getButton(9)?.item?.type)
        assertEquals(Component.text("Tab 2"), menu.title)
        assertNotEquals(initialWindowId, session.windowId)

        val openPackets = transport.packets.filterIsInstance<WrapperPlayServerOpenWindow>()
        assertEquals(2, openPackets.size)
        assertEquals(Component.text("Tab 2"), openPackets.last().title)
    }

    @Test
    fun `inventory snapshot slot mapping round-trips 9 to 44 accurately`() {
        val menuSize = 54
        for (playerSlot in 9..44) {
            val menuSlot = InventorySnapshot.mapPlayerWindowSlotToMenuSlot(playerSlot, menuSize)
            assertEquals(menuSize + (playerSlot - 9), menuSlot)
            assertEquals(playerSlot, InventorySnapshot.mapMenuSlotToPlayerWindowSlot(menuSlot, menuSize))
        }
        assertEquals(-1, InventorySnapshot.mapPlayerWindowSlotToMenuSlot(0, menuSize))
        assertEquals(-1, InventorySnapshot.mapPlayerWindowSlotToMenuSlot(45, menuSize))
    }
}
