package net.craftoriya.packetuxui.types

enum class InventoryType(val size: Int) {
    GENERIC9X1(9),
    GENERIC9X2(18),
    GENERIC9X3(27),
    GENERIC9X4(36),
    GENERIC9X5(45),
    GENERIC9X6(54),
    GENERIC3X3(9),
    CRAFTER3X3(10),
    ANVIL(3),
    BEACON(1),
    BLAST_FURNACE(3),
    BREWING_STAND(4),
    CRAFTING_TABLE(10),
    ENCHANTMENT_TABLE(2),
    FURNACE(3),
    GRINDSTONE(3),
    HOPPER(5),
    LECTERN(0),
    LOOM(4),
    VILLAGER(3),
    SHULKER_BOX(27),
    SMITHING_TABLE(4),
    SMOKER(3),
    CARTOGRAPHY_TABLE(3),
    STONECUTTER(2),
    CUSTOM9X7(63),
    CUSTOM9X8(72),
    CUSTOM9X9(81),
    CUSTOM9X10(90);

    val lastIndex: Int get() = size - 1

    /**
     * Number of top container slots defined by Minecraft protocol for this window type.
     * For [CUSTOM9X7]..[CUSTOM9X10], the protocol container is [GENERIC9X6] (54 slots),
     * while the extra rows extend into the player's bottom inventory slots.
     */
    val baseSize: Int get() = if (isExtendedPlayerInventory) GENERIC9X6.size else size

    /**
     * True for extended menu types ([CUSTOM9X7]..[CUSTOM9X10]) that occupy 1..4 rows
     * of the player's bottom inventory.
     */
    val isExtendedPlayerInventory: Boolean get() = ordinal >= CUSTOM9X7.ordinal

    /**
     * Number of player inventory slots (from the top of the player's 36-slot inventory)
     * that are overridden by this menu type (0 for standard menus, 9/18/27/36 for CUSTOM9X7..10).
     */
    val overriddenPlayerSlots: Int get() = (size - baseSize).coerceAtLeast(0)

    fun containsSlot(slot: Int): Boolean = slot in 0 until size

    fun id(): Int = if (ordinal < 25) ordinal else GENERIC9X6.ordinal
}
