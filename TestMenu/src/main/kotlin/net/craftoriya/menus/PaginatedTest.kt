package net.craftoriya.menus

import com.github.retrooper.packetevents.protocol.component.ComponentTypes
import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import net.craftoriya.common.toComponent
import net.craftoriya.packetuxui.button.Button
import net.craftoriya.packetuxui.button.ButtonBuilder
import net.craftoriya.packetuxui.menu.Menu
import net.craftoriya.packetuxui.menu.PaginatedMenu
import net.craftoriya.packetuxui.types.InventoryType

class PaginatedTest {
    private val title = "pagination".toComponent()
    private val inventoryType: InventoryType = InventoryType.GENERIC9X6
    private val next = ButtonBuilder()
        .item(ItemStack.builder().type(ItemTypes.ARROW).build()).build()
    private val prev = ButtonBuilder()
        .item(ItemStack.builder().type(ItemTypes.SPECTRAL_ARROW).build()).build()

    fun getMenu(): PaginatedMenu {
        val buttons = mutableListOf<Button>()
        repeat(50) { i ->
            buttons += ButtonBuilder().item(ItemStack.builder()
                .type(ItemTypes.EMERALD)
                .component(ComponentTypes.ITEM_NAME, "<green>${i}".toComponent())
                .build()
            ).build()
        }

        return PaginatedMenu(
            title, inventoryType,
            mapOf(),
            buttons,
            (0..17).toList(),
            mapOf(
                20 to next
            ),
            mapOf(
                18 to prev
            )
        )
    }
}