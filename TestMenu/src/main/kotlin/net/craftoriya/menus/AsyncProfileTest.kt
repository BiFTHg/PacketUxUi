package net.craftoriya.menus

import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import net.craftoriya.common.toComponent
import net.craftoriya.packetuxui.button.Button
import net.craftoriya.packetuxui.button.ButtonBuilder
import net.craftoriya.packetuxui.button.ItemBuilder
import net.craftoriya.packetuxui.cooldown.CooldownPolicy
import net.craftoriya.packetuxui.menu.Menu
import net.craftoriya.packetuxui.menu.SimpleMenu
import net.craftoriya.packetuxui.menu.Tab
import net.craftoriya.packetuxui.menu.TabbedPaginatedMenu
import net.craftoriya.packetuxui.service.MenuService
import net.craftoriya.packetuxui.session.MenuSession
import net.craftoriya.packetuxui.types.InventoryType
import org.bukkit.entity.Player

/**
 * Parody of CfMenus's ProfileMenu + ChooseCosmeticMenu to test async DB loading,
 * mid-load menu transitions, title updates, and automatic coroutine cancellation.
 */
class AsyncProfileTest(
    private val service: MenuService
) {
    private var equippedCosmetic: String = "None"
    private var equippedMedal: String = "Starter"

    fun openProfile(player: Player) {
        val loadingPlaceholder = ButtonBuilder()
            .item(
                ItemBuilder()
                    .itemType(ItemTypes.GRAY_STAINED_GLASS_PANE)
                    .name("<gray>Завантаження з БД...".toComponent())
                    .build()
            )
            .build()

        val staticButtons = mapOf(
            // Player head / profile icon
            2 to ButtonBuilder()
                .item(
                    ItemBuilder()
                        .itemType(ItemTypes.PLAYER_HEAD)
                        .name("<gold><bold>${player.name}".toComponent())
                        .lore("<gray>Профіль гравця (тест)".toComponent())
                        .build()
                )
                .build(),

            // Online indicator
            23 to ButtonBuilder()
                .item(
                    ItemBuilder()
                        .itemType(ItemTypes.LIME_DYE)
                        .name("<green>● Онлайн".toComponent())
                        .build()
                )
                .build(),

            // Instant jump to Cosmetics (available even while DB is still loading!)
            0 to ButtonBuilder()
                .item(
                    ItemBuilder()
                        .itemType(ItemTypes.LEATHER_HELMET)
                        .name("<aqua>Косметика <gray>(клікни під час завантаження!)".toComponent())
                        .lore(
                            "<gray>Поточна: <white>$equippedCosmetic".toComponent(),
                            "<yellow>ЛКМ — відкрити вибір косметики".toComponent(),
                            "<dark_gray>Перевірка: БД профілю НЕ перезапише це меню".toComponent()
                        )
                        .build()
                )
                .click { ctx -> openCosmeticsAsync(ctx.player) }
                .cooldown(500)
                .build(),

            // Placeholders that will be populated asynchronously
            6 to loadingPlaceholder,
            15 to loadingPlaceholder,
            24 to loadingPlaceholder,
            31 to loadingPlaceholder,

            // Exit button
            53 to ButtonBuilder()
                .item(
                    ItemBuilder()
                        .itemType(ItemTypes.BARRIER)
                        .name("<red>Закрити меню".toComponent())
                        .build()
                )
                .click { ctx -> ctx.session.close() }
                .build()
        )

        val profileMenu = object : SimpleMenu(
            title = "<gradient:#ff9a00:#ff3b00><bold>Профіль</bold></gradient> <gray>(завантаження...)".toComponent(),
            type = InventoryType.GENERIC9X6,
            staticButtons = staticButtons,
            cooldown = CooldownPolicy(delayMs = 200)
        ) {
            override suspend fun onLoad(session: MenuSession) {
                try {
                    // Step 1: Simulate first SQL query (balances) after 1.5s
                    delay(1500)
                    session.updateButtons(
                        mapOf(
                            6 to ButtonBuilder()
                                .item(
                                    ItemBuilder()
                                        .itemType(ItemTypes.GOLD_INGOT)
                                        .name("<gold>Прайм баланс: <white>1,250".toComponent())
                                        .lore("<gray>Завантажено з БД (1.5s)".toComponent())
                                        .build()
                                )
                                .build(),
                            15 to ButtonBuilder()
                                .item(
                                    ItemBuilder()
                                        .itemType(ItemTypes.IRON_INGOT)
                                        .name("<aqua>Мінор баланс: <white>48,900".toComponent())
                                        .lore("<gray>Завантажено з БД (1.5s)".toComponent())
                                        .build()
                                )
                                .build(),
                            24 to ButtonBuilder()
                                .item(
                                    ItemBuilder()
                                        .itemType(ItemTypes.PAPER)
                                        .name("<light_purple>Сезонні паси: <gray>відсутні".toComponent())
                                        .build()
                                )
                                .build()
                        ),
                        merge = true
                    )

                    // Step 2: Simulate second slower SQL query (medals + level) after another 1.5s (total 3s)
                    delay(1500)
                    session.updateButton(
                        slot = 31,
                        button = ButtonBuilder()
                            .item(
                                ItemBuilder()
                                    .itemType(ItemTypes.NETHER_STAR)
                                    .name("<yellow>Медаль: <white>$equippedMedal".toComponent())
                                    .lore(
                                        "<gray>Завантажено з БД (3.0s)".toComponent(),
                                        "<green>ЛКМ — переключити медаль".toComponent(),
                                        "<red>ПКМ — зняти медаль".toComponent()
                                    )
                                    .build()
                            )
                            .suspendClick {
                                // Simulate async DB write bound to this session
                                delay(400)
                                equippedMedal = if (buttonType.isRight) {
                                    "Немає"
                                } else if (equippedMedal == "Starter") {
                                    "Champion"
                                } else {
                                    "Starter"
                                }
                                player.sendMessage("<green>[DB] Медаль оновлено: <white>$equippedMedal".toComponent())
                                openProfile(player)
                            }
                            .cooldown(500)
                            .build()
                    )

                    // Update title with loaded level (allocates fresh windowId, keeps session alive)
                    session.setTitle("<gradient:#ff9a00:#ff3b00><bold>Профіль</bold></gradient> <yellow>[LVL 42]".toComponent())
                } catch (e: CancellationException) {
                    player.sendMessage("<dark_gray>[TestMenu] Корутину БД профілю скасовано (меню закрито або перемкнуто).".toComponent())
                    throw e
                }
            }
        }

        service.open(player, profileMenu)
    }

    fun openCosmeticsAsync(player: Player) {
        val loadingMenu = SimpleMenu(
            title = "<aqua><bold>Косметика</bold> <gray>(завантаження 2с...)".toComponent(),
            type = InventoryType.GENERIC9X6,
            staticButtons = mapOf(
                22 to ButtonBuilder()
                    .item(
                        ItemBuilder()
                            .itemType(ItemTypes.CLOCK)
                            .name("<yellow>Запит до БД косметики...".toComponent())
                            .lore(
                                "<gray>Спробуй закрити меню (Esc) до завершення 2с —".toComponent(),
                                "<gray>воно НЕ відкриється знову!".toComponent()
                            )
                            .build()
                    )
                    .build(),
                49 to ButtonBuilder()
                    .item(
                        ItemBuilder()
                            .itemType(ItemTypes.ARROW)
                            .name("<red>← Назад у профіль".toComponent())
                            .build()
                    )
                    .click { ctx -> openProfile(ctx.player) }
                    .build()
            )
        )

        service.openAsync(player, loadingMenu) {
            try {
                // Simulate 2s SQL query for cosmetics
                delay(2000)
                buildCosmeticsMenu()
            } catch (e: CancellationException) {
                player.sendMessage("<dark_gray>[TestMenu] Завантаження косметики скасовано — зомбі-меню не відкриється!".toComponent())
                throw e
            }
        }
    }

    private fun buildCosmeticsMenu(): Menu {
        val hatsTabBtn = ButtonBuilder()
            .item(ItemBuilder().itemType(ItemTypes.GOLDEN_HELMET).name("<gold>Капелюхи".toComponent()).build())
            .build()
        val wingsTabBtn = ButtonBuilder()
            .item(ItemBuilder().itemType(ItemTypes.ELYTRA).name("<aqua>Крила".toComponent()).build())
            .build()

        val hats = List(16) { i -> cosmeticOption("Hat #${i + 1}", ItemTypes.CARVED_PUMPKIN) }
        val wings = List(12) { i -> cosmeticOption("Wings #${i + 1}", ItemTypes.FEATHER) }

        val prevBtn = ButtonBuilder()
            .item(ItemBuilder().itemType(ItemTypes.SPECTRAL_ARROW).name("<yellow>← Попередня".toComponent()).build())
            .build()
        val nextBtn = ButtonBuilder()
            .item(ItemBuilder().itemType(ItemTypes.ARROW).name("<yellow>Наступна →".toComponent()).build())
            .build()
        val backBtn = ButtonBuilder()
            .item(ItemBuilder().itemType(ItemTypes.DARK_OAK_DOOR).name("<red>← Назад у профіль".toComponent()).build())
            .click { ctx -> openProfile(ctx.player) }
            .build()

        val paginationSlots = buildList {
            addAll(9..15)
            addAll(18..24)
        }

        return TabbedPaginatedMenu(
            title = "<aqua><bold>Косметика</bold> <gold>[Капелюхи]".toComponent(),
            type = InventoryType.GENERIC9X6,
            tabs = mapOf(
                0 to Tab(hatsTabBtn, hats),
                1 to Tab(wingsTabBtn, wings)
            ),
            paginationSlots = paginationSlots,
            prevPageButtons = mapOf(46 to prevBtn),
            nextPageButtons = mapOf(50 to nextBtn),
            staticButtons = mapOf(49 to backBtn),
            onTabChange = { _, tabSlot, _ ->
                val tabName = if (tabSlot == 0) "<gold>[Капелюхи]" else "<aqua>[Крила]"
                "<aqua><bold>Косметика</bold> $tabName".toComponent()
            }
        )
    }

    private fun cosmeticOption(label: String, icon: com.github.retrooper.packetevents.protocol.item.type.ItemType): Button {
        val isEquipped = equippedCosmetic == label
        return ButtonBuilder()
            .item(
                ItemBuilder()
                    .itemType(icon)
                    .name((if (isEquipped) "<green>✔ $label" else "<white>$label").toComponent())
                    .lore(
                        (if (isEquipped) "<green>Одягнено" else "<yellow>Клік — одягнути (симуляція БД 0.5с)").toComponent()
                    )
                    .build()
            )
            .suspendClick {
                delay(500)
                equippedCosmetic = label
                player.sendMessage("<green>[DB] Одягнено косметику: <white>$label".toComponent())
                openCosmeticsAsync(player)
            }
            .cooldown(500)
            .build()
    }

    fun openExtended9x10(player: Player) {
        val buttons = mutableMapOf<Int, Button>()
        for (slot in 54..89) {
            buttons[slot] = ButtonBuilder()
                .item(
                    ItemBuilder()
                        .itemType(if (slot >= 81) ItemTypes.LIME_STAINED_GLASS_PANE else ItemTypes.LIGHT_BLUE_STAINED_GLASS_PANE)
                        .name("<aqua>Слот інвентаря гравця #$slot".toComponent())
                        .lore("<gray>Після закриття твій інвентар відновиться".toComponent())
                        .build()
                )
                .click { ctx ->
                    ctx.player.sendMessage("<green>Клік по розширеному слоту #$slot".toComponent())
                }
                .build()
        }
        buttons[4] = ButtonBuilder()
            .item(ItemBuilder().itemType(ItemTypes.BARRIER).name("<red>Закрити і відновити інвентар".toComponent()).build())
            .click { ctx -> ctx.session.close() }
            .build()

        val menu = SimpleMenu(
            title = "<light_purple><bold>Розширене меню 9x10 (90 слотів)".toComponent(),
            type = InventoryType.CUSTOM9X10,
            staticButtons = buttons
        )
        service.open(player, menu)
    }
}
