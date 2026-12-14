package net.craftoriya.menus

import com.github.retrooper.packetevents.protocol.item.enchantment.type.EnchantmentTypes
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import net.craftoriya.common.toComponent
import net.craftoriya.packetuxui.button.ButtonBuilder
import net.craftoriya.packetuxui.button.ItemBuilder
import net.craftoriya.packetuxui.cooldown.CooldownPolicy
import net.craftoriya.packetuxui.menu.Menu
import net.craftoriya.packetuxui.menu.SimpleMenu
import net.craftoriya.packetuxui.types.InventoryType

class Static3x9 {

    private val item1 = ItemBuilder()
        .itemType(ItemTypes.RED_WOOL)
        .name("<red>Red Wool".toComponent())
        .lore(
            "<#f7983e>Red Wool".toComponent(),
            "<#f7b33e>Red Wool".toComponent(),
            "<#f7c93e>Red Wool".toComponent(),
        )
        .amount(4)
        .enchantment(EnchantmentTypes.FIRE_ASPECT, 2, visible = true)
        .build()

    private val item2 = ItemBuilder()
        .itemType(ItemTypes.ACACIA_SIGN)
        .name("<rainbow>Cool sign".toComponent())
        .lore(
            "<#f7983e>smthn".toComponent(),
            "<#f7b33e>invisible enchantment".toComponent(),
        )
        .amount(64)
        .enchantment(EnchantmentTypes.UNBREAKING, 2, visible = false)
        .build()

    private val button1 = ButtonBuilder()
        .item(item1)
        .click {
            it.player.sendMessage("You clicked slot ${it.slot} with button ${it.buttonType}".toComponent())
        }
        .build()

    private val button2 = ButtonBuilder()
        .item(item2)
        .build()

    fun getMenu(): Menu {
        return SimpleMenu(
            title = "<gradient:#ff6d2e:#ff2e62><bold>First packet menu".toComponent(),
            type = InventoryType.GENERIC9X3,
            staticButtons = mapOf(
                0 to button1,
                4 to button1,
                8 to button2,
                12 to button2,
                16 to button1,
                20 to button1,
                24 to button2,
            ),
            cooldown = CooldownPolicy(
                delayMs = 5000,
                onCooldown = { it.player.sendMessage("Menu cooldown bigger so it overrides item's one".toComponent()) },
                freezeMs = 1000
            )
        )
    }
}
