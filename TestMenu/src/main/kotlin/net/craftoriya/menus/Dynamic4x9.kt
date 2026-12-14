package net.craftoriya.menus

import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import net.craftoriya.common.toComponent
import net.craftoriya.packetuxui.button.ButtonBuilder
import net.craftoriya.packetuxui.button.ItemBuilder
import net.craftoriya.packetuxui.menu.Menu
import net.craftoriya.packetuxui.menu.SimpleMenu
import net.craftoriya.packetuxui.session.MenuSession
import net.craftoriya.packetuxui.types.InventoryType
import kotlin.random.Random

class Dynamic4x9 {
    private val stone: ItemStack = ItemStack.builder().type(ItemTypes.STONE).build()
    private val air: ItemStack = ItemStack.builder().type(ItemTypes.AIR).build()
    private val name = "<gradient:#ff1493:#1e90ff><bold>Styled Background".toComponent()

    fun getMenu(): Menu {
        val baseButtons = (0 until 27).associateWith { slot ->
            ButtonBuilder()
                .item(
                    ItemBuilder()
                        .itemType(if (slot % 2 == 0) ItemTypes.BLUE_STAINED_GLASS_PANE else ItemTypes.PINK_STAINED_GLASS_PANE)
                        .name("<dark_gray><italic>Background Tile".toComponent())
                        .build()
                )
                .click { ctx ->
                    ctx.session.updateItem(slot, stone)
                }
                .build()
        }

        return object : SimpleMenu(
            title = name,
            type = InventoryType.GENERIC9X3,
            staticButtons = baseButtons
        ) {
            override suspend fun onLoad(session: MenuSession) {
                while (session.isActive && session.scope.isActive) {
                    delay(200)
                    val updates = mutableMapOf<Int, ItemStack>()
                    for (i in 0 until 27) {
                        if (Random.nextFloat() * 100 < 10) {
                            updates[i] = if (Random.nextBoolean()) {
                                baseButtons[i]?.item ?: air
                            } else {
                                air
                            }
                        }
                    }
                    if (updates.isNotEmpty()) {
                        session.updateItems(updates)
                    }
                }
            }
        }
    }
}
