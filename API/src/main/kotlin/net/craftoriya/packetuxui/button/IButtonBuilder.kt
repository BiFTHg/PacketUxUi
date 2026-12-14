package net.craftoriya.packetuxui.button

import com.github.retrooper.packetevents.protocol.item.ItemStack
import net.craftoriya.packetuxui.cooldown.CooldownPolicy
import net.craftoriya.packetuxui.types.ClickContext
import net.craftoriya.packetuxui.types.ClickExecutionThread

interface IButtonBuilder {
    fun item(item: ItemStack): IButtonBuilder
    fun click(handler: (ClickContext) -> Unit): IButtonBuilder
    fun suspendClick(handler: suspend ClickContext.() -> Unit): IButtonBuilder
    fun executeCommand(vararg commands: String): IButtonBuilder
    fun makePlayerExecuteCommand(vararg commands: String): IButtonBuilder
    fun cooldown(policy: CooldownPolicy): IButtonBuilder
    fun cooldown(delayMs: Long, freezeMs: Long = 0L, onCooldown: ((ClickContext) -> Unit)? = null): IButtonBuilder
    fun executionThread(thread: ClickExecutionThread): IButtonBuilder
    fun build(): Button
}
