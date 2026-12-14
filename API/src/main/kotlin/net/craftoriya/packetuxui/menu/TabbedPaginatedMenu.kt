package net.craftoriya.packetuxui.menu

import net.craftoriya.packetuxui.button.Button
import net.craftoriya.packetuxui.cooldown.CooldownPolicy
import net.craftoriya.packetuxui.session.MenuSession
import net.craftoriya.packetuxui.types.ClickExecutionThread
import net.craftoriya.packetuxui.types.InventoryType
import net.kyori.adventure.text.Component
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

open class TabbedPaginatedMenu(
    title: Component,
    type: InventoryType,
    private val tabs: Map<Int, Tab>,
    private val paginationSlots: List<Int>,
    private val nextPageButtons: Map<Int, Button> = emptyMap(),
    private val prevPageButtons: Map<Int, Button> = emptyMap(),
    private val staticButtons: Map<Int, Button> = emptyMap(),
    initialTabSlot: Int = tabs.keys.firstOrNull()
        ?: throw IllegalArgumentException("Tabs map cannot be empty."),
    private val onTabChange: ((session: MenuSession, tabSlot: Int, tab: Tab) -> Component?)? = null,
    private val prevPageButtonProvider: ((currentPage: Int, totalPages: Int, enabled: Boolean) -> Button)? = null,
    private val nextPageButtonProvider: ((currentPage: Int, totalPages: Int, enabled: Boolean) -> Button)? = null,
    cooldown: CooldownPolicy = CooldownPolicy.NONE,
    allowPlayerInventory: Boolean = false,
    hidePlayerInventory: Boolean = type.isExtendedPlayerInventory,
    clickThread: ClickExecutionThread = ClickExecutionThread.MAIN_THREAD
) : Menu(title, type, cooldown, allowPlayerInventory, hidePlayerInventory, clickThread) {

    init {
        require(tabs.containsKey(initialTabSlot)) {
            "initialTabSlot $initialTabSlot is not present in tabs map"
        }
    }

    @Volatile
    var activeTabSlot: Int = initialTabSlot
        private set

    private val pageStates = ConcurrentHashMap<Int, Int>()
    val pageSize: Int = paginationSlots.size

    fun currentPage(tabSlot: Int = activeTabSlot): Int = pageStates[tabSlot] ?: 0

    fun pageCount(tabSlot: Int = activeTabSlot): Int {
        val tab = tabs[tabSlot] ?: return 1
        return if (pageSize <= 0 || tab.buttons.isEmpty()) 1
        else ceil(tab.buttons.size.toDouble() / pageSize).toInt()
    }

    fun setActiveTab(tabSlot: Int, updatedTitle: Component? = null) {
        if (!tabs.containsKey(tabSlot)) return
        activeTabSlot = tabSlot
        if (updatedTitle != null) {
            title = updatedTitle
        }
    }

    fun selectTab(tabSlot: Int, session: MenuSession) {
        val tab = tabs[tabSlot] ?: return
        if (tabSlot == activeTabSlot) return
        activeTabSlot = tabSlot
        val updatedTitle = onTabChange?.invoke(session, tabSlot, tab)
        if (updatedTitle != null) {
            session.setTitleAndRedraw(updatedTitle)
        } else {
            session.redraw()
        }
    }

    fun setPage(page: Int, session: MenuSession) {
        val tabSlot = activeTabSlot
        val clamped = page.coerceIn(0, pageCount(tabSlot) - 1)
        if (clamped == currentPage(tabSlot)) return
        pageStates[tabSlot] = clamped
        session.redraw()
    }

    override fun render(canvas: MenuCanvas) {
        canvas.putAll(staticButtons)

        val currentTabSlot = activeTabSlot
        val activeTab = tabs[currentTabSlot] ?: return
        val maxPage = pageCount(currentTabSlot) - 1
        val currentPage = currentPage(currentTabSlot).coerceIn(0, maxPage)
        pageStates[currentTabSlot] = currentPage

        for ((slot, tab) in tabs) {
            if (slot == currentTabSlot) {
                for ((individualSlot, individualBtn) in tab.tabIndividualButtons) {
                    canvas.putIfAbsent(individualSlot, individualBtn)
                }
            }
            val origClick = tab.tabButton.onClick
            canvas[slot] = tab.tabButton.copy(onClick = { ctx ->
                origClick?.invoke(ctx)
                selectTab(slot, ctx.session)
            })
        }

        if (pageSize > 0 && activeTab.buttons.isNotEmpty()) {
            val start = currentPage * pageSize
            val end = (start + pageSize).coerceAtMost(activeTab.buttons.size)
            for (i in start until end) {
                canvas[paginationSlots[i - start]] = activeTab.buttons[i]
            }
        }

        val totalPages = pageCount(currentTabSlot)
        val displayPage = currentPage + 1
        val hasPrev = currentPage > 0
        val hasNext = pageSize > 0 && ((currentPage + 1) * pageSize) < activeTab.buttons.size

        if (prevPageButtonProvider != null) {
            val baseBtn = prevPageButtonProvider.invoke(displayPage, totalPages, hasPrev)
            for (slot in prevPageButtons.keys) {
                canvas[slot] = if (hasPrev) {
                    val origClick = baseBtn.onClick
                    baseBtn.copy(onClick = { ctx ->
                        origClick?.invoke(ctx)
                        setPage(currentPage - 1, ctx.session)
                    })
                } else {
                    baseBtn.copy(onClick = null, onSuspendClick = null)
                }
            }
        } else if (hasPrev) {
            for ((slot, button) in prevPageButtons) {
                val origClick = button.onClick
                canvas[slot] = button.copy(onClick = { ctx ->
                    origClick?.invoke(ctx)
                    setPage(currentPage - 1, ctx.session)
                })
            }
        }

        if (nextPageButtonProvider != null) {
            val baseBtn = nextPageButtonProvider.invoke(displayPage, totalPages, hasNext)
            for (slot in nextPageButtons.keys) {
                canvas[slot] = if (hasNext) {
                    val origClick = baseBtn.onClick
                    baseBtn.copy(onClick = { ctx ->
                        origClick?.invoke(ctx)
                        setPage(currentPage + 1, ctx.session)
                    })
                } else {
                    baseBtn.copy(onClick = null, onSuspendClick = null)
                }
            }
        } else if (hasNext) {
            for ((slot, button) in nextPageButtons) {
                val origClick = button.onClick
                canvas[slot] = button.copy(onClick = { ctx ->
                    origClick?.invoke(ctx)
                    setPage(currentPage + 1, ctx.session)
                })
            }
        }
    }
}
