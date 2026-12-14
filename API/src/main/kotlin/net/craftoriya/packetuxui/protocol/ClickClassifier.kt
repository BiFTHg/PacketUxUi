package net.craftoriya.packetuxui.protocol

import com.github.retrooper.packetevents.protocol.item.ItemStack
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow.WindowClickType
import net.craftoriya.packetuxui.types.ButtonType
import net.craftoriya.packetuxui.types.ClickData
import net.craftoriya.packetuxui.types.ClickType

/**
 * Stateless classifier translating PacketEvents [WrapperPlayClientClickWindow] into
 * PacketUxUi [ClickData].
 */
object ClickClassifier {

    fun classify(packet: WrapperPlayClientClickWindow): ClickData {
        return classify(packet.windowClickType, packet.button, packet.carriedItemStack)
    }

    fun classify(
        windowClickType: WindowClickType,
        button: Int,
        carriedItemStack: ItemStack?
    ): ClickData {
        val hasCarriedItem = carriedItemStack != null &&
            carriedItemStack !== ItemStack.EMPTY &&
            !carriedItemStack.isEmpty &&
            carriedItemStack.type != ItemTypes.AIR

        return when (windowClickType) {
            WindowClickType.PICKUP -> {
                val clickType = if (hasCarriedItem) ClickType.PICKUP else ClickType.PLACE
                val buttonType = if (button == 0) ButtonType.LEFT else ButtonType.RIGHT
                ClickData(buttonType, clickType)
            }

            WindowClickType.QUICK_MOVE -> {
                val buttonType = if (button == 0) ButtonType.SHIFT_LEFT else ButtonType.SHIFT_RIGHT
                ClickData(buttonType, ClickType.SHIFT_CLICK)
            }

            WindowClickType.SWAP -> {
                val buttonType = when (button) {
                    in 0..8 -> ButtonType.fromHotbarSlot(button) ?: ButtonType.LEFT
                    40 -> ButtonType.OFFHAND_SWAP
                    else -> ButtonType.LEFT
                }
                ClickData(buttonType, ClickType.SWAP)
            }

            WindowClickType.CLONE -> ClickData(ButtonType.MIDDLE, ClickType.CLONE)

            WindowClickType.THROW -> {
                val buttonType = if (button == 0) ButtonType.DROP else ButtonType.CTRL_DROP
                ClickData(buttonType, ClickType.THROW)
            }

            WindowClickType.QUICK_CRAFT -> when (button) {
                0 -> ClickData(ButtonType.LEFT, ClickType.DRAG_START)
                4 -> ClickData(ButtonType.RIGHT, ClickType.DRAG_START)
                8 -> ClickData(ButtonType.MIDDLE, ClickType.DRAG_START)

                1 -> ClickData(ButtonType.LEFT, ClickType.DRAG_ADD)
                5 -> ClickData(ButtonType.RIGHT, ClickType.DRAG_ADD)
                9 -> ClickData(ButtonType.MIDDLE, ClickType.DRAG_ADD)

                2 -> ClickData(ButtonType.LEFT, ClickType.DRAG_END)
                6 -> ClickData(ButtonType.RIGHT, ClickType.DRAG_END)
                10 -> ClickData(ButtonType.MIDDLE, ClickType.DRAG_END)

                else -> ClickData(ButtonType.LEFT, ClickType.UNDEFINED)
            }

            WindowClickType.PICKUP_ALL -> ClickData(ButtonType.DOUBLE_CLICK, ClickType.PICKUP_ALL)

            else -> ClickData(ButtonType.LEFT, ClickType.UNDEFINED)
        }
    }
}
