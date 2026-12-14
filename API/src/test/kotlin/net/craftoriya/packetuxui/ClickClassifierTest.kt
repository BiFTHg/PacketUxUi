package net.craftoriya.packetuxui

import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow.WindowClickType
import net.craftoriya.packetuxui.protocol.ClickClassifier
import net.craftoriya.packetuxui.types.ButtonType
import net.craftoriya.packetuxui.types.ClickType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ClickClassifierTest {

    init {
        TestPacketEvents.ensureInitialized()
    }

    private val stone by lazy { ItemStack.builder().type(ItemTypes.STONE).build() }

    @Test
    fun `classifies left and right pickup vs place consistently`() {
        val leftPickup = ClickClassifier.classify(WindowClickType.PICKUP, 0, stone)
        assertEquals(ButtonType.LEFT, leftPickup.buttonType)
        assertEquals(ClickType.PICKUP, leftPickup.clickType)

        val leftPlace = ClickClassifier.classify(WindowClickType.PICKUP, 0, ItemStack.EMPTY)
        assertEquals(ButtonType.LEFT, leftPlace.buttonType)
        assertEquals(ClickType.PLACE, leftPlace.clickType)

        val rightPickup = ClickClassifier.classify(WindowClickType.PICKUP, 1, stone)
        assertEquals(ButtonType.RIGHT, rightPickup.buttonType)
        assertEquals(ClickType.PICKUP, rightPickup.clickType)

        val rightPlace = ClickClassifier.classify(WindowClickType.PICKUP, 1, ItemStack.EMPTY)
        assertEquals(ButtonType.RIGHT, rightPlace.buttonType)
        assertEquals(ClickType.PLACE, rightPlace.clickType)
    }

    @Test
    fun `classifies shift, swap, throw, clone, drag, and double click`() {
        assertEquals(ButtonType.SHIFT_LEFT, ClickClassifier.classify(WindowClickType.QUICK_MOVE, 0, null).buttonType)
        assertEquals(ButtonType.SHIFT_RIGHT, ClickClassifier.classify(WindowClickType.QUICK_MOVE, 1, null).buttonType)

        assertEquals(ButtonType.NUM_1, ClickClassifier.classify(WindowClickType.SWAP, 0, null).buttonType)
        assertEquals(ButtonType.NUM_9, ClickClassifier.classify(WindowClickType.SWAP, 8, null).buttonType)
        assertEquals(ButtonType.OFFHAND_SWAP, ClickClassifier.classify(WindowClickType.SWAP, 40, null).buttonType)

        assertEquals(ButtonType.MIDDLE, ClickClassifier.classify(WindowClickType.CLONE, 2, null).buttonType)
        assertEquals(ButtonType.DROP, ClickClassifier.classify(WindowClickType.THROW, 0, null).buttonType)
        assertEquals(ButtonType.CTRL_DROP, ClickClassifier.classify(WindowClickType.THROW, 1, null).buttonType)

        assertEquals(ClickType.DRAG_START, ClickClassifier.classify(WindowClickType.QUICK_CRAFT, 0, stone).clickType)
        assertEquals(ClickType.DRAG_ADD, ClickClassifier.classify(WindowClickType.QUICK_CRAFT, 1, stone).clickType)
        assertEquals(ClickType.DRAG_END, ClickClassifier.classify(WindowClickType.QUICK_CRAFT, 2, stone).clickType)

        assertEquals(ButtonType.DOUBLE_CLICK, ClickClassifier.classify(WindowClickType.PICKUP_ALL, 0, stone).buttonType)
    }
}
