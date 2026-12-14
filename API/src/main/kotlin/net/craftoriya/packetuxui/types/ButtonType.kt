package net.craftoriya.packetuxui.types

enum class ButtonType {
    LEFT,
    RIGHT,
    MIDDLE,
    SHIFT_LEFT,
    SHIFT_RIGHT,
    DROP,
    CTRL_DROP,
    DOUBLE_CLICK,
    OFFHAND_SWAP,
    NUM_1,
    NUM_2,
    NUM_3,
    NUM_4,
    NUM_5,
    NUM_6,
    NUM_7,
    NUM_8,
    NUM_9;

    val isLeft: Boolean
        get() = this == LEFT || this == SHIFT_LEFT

    val isRight: Boolean
        get() = this == RIGHT || this == SHIFT_RIGHT

    val isShift: Boolean
        get() = this == SHIFT_LEFT || this == SHIFT_RIGHT

    companion object {
        private val HOTBAR_BUTTONS = arrayOf(
            NUM_1, NUM_2, NUM_3, NUM_4, NUM_5, NUM_6, NUM_7, NUM_8, NUM_9
        )

        fun fromHotbarSlot(slot: Int): ButtonType? = HOTBAR_BUTTONS.getOrNull(slot)
    }
}
