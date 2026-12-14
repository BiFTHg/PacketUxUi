package net.craftoriya.packetuxui.menu

import net.craftoriya.packetuxui.button.Button
import net.craftoriya.packetuxui.cooldown.CooldownPolicy
import net.craftoriya.packetuxui.session.MenuSession
import net.craftoriya.packetuxui.types.ClickExecutionThread
import net.craftoriya.packetuxui.types.InventoryType
import net.kyori.adventure.text.Component
import kotlin.math.ceil

open class PaginatedMenu(
    title: Component,
    type: InventoryType,
    private val staticButtons: Map<Int, Button> = emptyMap(),
    private val paginationButtons: List<Button>,
    private val paginationSlots: List<Int>,
    private val nextPageButtons: Map<Int, Button> = emptyMap(),
    private val prevPageButtons: Map<Int, Button> = emptyMap(),
    private val prevPageButtonProvider: ((currentPage: Int, totalPages: Int, enabled: Boolean) -> Button)? = null,
    private val nextPageButtonProvider: ((currentPage: Int, totalPages: Int, enabled: Boolean) -> Button)? = null,
    cooldown: CooldownPolicy = CooldownPolicy.NONE,
    allowPlayerInventory: Boolean = false,
    hidePlayerInventory: Boolean = type.isExtendedPlayerInventory,
    clickThread: ClickExecutionThread = ClickExecutionThread.MAIN_THREAD
) : Menu(title, type, cooldown, allowPlayerInventory, hidePlayerInventory, clickThread) {

    @Volatile
    var currentPage: Int = 0
        private set

    val pageSize: Int = paginationSlots.size

    val pageCount: Int
        get() = if (pageSize <= 0 || paginationButtons.isEmpty()) 1
        else ceil(paginationButtons.size.toDouble() / pageSize).toInt()

    fun hasPreviousPage(): Boolean = currentPage > 0

    fun hasNextPage(): Boolean = pageSize > 0 && ((currentPage + 1) * pageSize) < paginationButtons.size

    fun setPage(page: Int, session: MenuSession) {
        val clamped = page.coerceIn(0, pageCount - 1)
        if (clamped == currentPage) return
        currentPage = clamped
        session.redraw()
    }

    fun nextPage(session: MenuSession) = setPage(currentPage + 1, session)

    fun prevPage(session: MenuSession) = setPage(currentPage - 1, session)

    override fun render(canvas: MenuCanvas) {
        canvas.putAll(staticButtons)

        if (pageSize > 0 && paginationButtons.isNotEmpty()) {
            val safePage = currentPage.coerceIn(0, pageCount - 1)
            currentPage = safePage
            val start = safePage * pageSize
            val end = (start + pageSize).coerceAtMost(paginationButtons.size)
            for (i in start until end) {
                canvas[paginationSlots[i - start]] = paginationButtons[i]
            }
        }

        val totalPages = pageCount
        val displayPage = currentPage + 1
        val hasPrev = hasPreviousPage()
        val hasNext = hasNextPage()

        if (prevPageButtonProvider != null) {
            val baseBtn = prevPageButtonProvider.invoke(displayPage, totalPages, hasPrev)
            for (slot in prevPageButtons.keys) {
                canvas[slot] = if (hasPrev) {
                    val origClick = baseBtn.onClick
                    baseBtn.copy(onClick = { ctx ->
                        origClick?.invoke(ctx)
                        prevPage(ctx.session)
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
                    prevPage(ctx.session)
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
                        nextPage(ctx.session)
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
                    nextPage(ctx.session)
                })
            }
        }
    }
}
