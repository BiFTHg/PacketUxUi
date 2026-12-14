package net.craftoriya.menus

import com.github.retrooper.packetevents.protocol.component.ComponentTypes
import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import net.craftoriya.common.toComponent
import net.craftoriya.packetuxui.button.Button
import net.craftoriya.packetuxui.button.ButtonBuilder
import net.craftoriya.packetuxui.button.ItemBuilder
import net.craftoriya.packetuxui.menu.Tab
import net.craftoriya.packetuxui.menu.TabbedPaginatedMenu
import net.craftoriya.packetuxui.types.InventoryType

class TabbedTest {
    private val title = "tabbed".toComponent()
    private val inventoryType: InventoryType = InventoryType.GENERIC9X6
    private val next = ButtonBuilder()
        .item(ItemStack.builder().type(ItemTypes.ARROW).build()).build()
    private val prev = ButtonBuilder()
        .item(ItemStack.builder().type(ItemTypes.SPECTRAL_ARROW).build()).build()

    fun getMenu(): TabbedPaginatedMenu {
        val emeraldTab = ButtonBuilder()
            .item(ItemBuilder().itemType(ItemTypes.EMERALD_BLOCK).build())
            .build()
        val emeralds = List(50) { i ->
            ButtonBuilder().item(
                ItemStack.builder()
                    .type(ItemTypes.EMERALD)
                    .component(ComponentTypes.ITEM_NAME, "<green>$i".toComponent())
                    .build()
            ).build()
        }

        val diamondsTab = ButtonBuilder()
            .item(ItemBuilder().itemType(ItemTypes.DIAMOND_BLOCK).build())
            .build()
        val diamonds = List(100) { i ->
            ButtonBuilder().item(
                ItemStack.builder()
                    .type(ItemTypes.DIAMOND)
                    .component(ComponentTypes.ITEM_NAME, "<aqua>$i".toComponent())
                    .build()
            ).build()
        }

        val tabs = mapOf(
            2 to Tab(emeraldTab, emeralds),
            4 to Tab(diamondsTab, diamonds)
        )
        return TabbedPaginatedMenu(
            title = title,
            type = inventoryType,
            tabs = tabs,
            paginationSlots = (9..26).toList(),
            nextPageButtons = mapOf(30 to next),
            prevPageButtons = mapOf(28 to prev),
            staticButtons = emptyMap()
        )
    }
}
