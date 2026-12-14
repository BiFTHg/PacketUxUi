package net.craftoriya.packetuxui.button

import com.github.retrooper.packetevents.protocol.item.ItemStack
import net.craftoriya.packetuxui.cooldown.CooldownPolicy
import net.craftoriya.packetuxui.types.ClickContext
import net.craftoriya.packetuxui.types.ClickExecutionThread

class ButtonBuilder : IButtonBuilder {
    private var item: ItemStack = ItemStack.EMPTY
    private var onClick: ((ClickContext) -> Unit)? = null
    private var onSuspendClick: (suspend ClickContext.() -> Unit)? = null
    private var cooldown: CooldownPolicy = CooldownPolicy.NONE
    private val consoleCommands = mutableListOf<String>()
    private val playerCommands = mutableListOf<String>()
    private var executionThread: ClickExecutionThread? = null

    override fun item(item: ItemStack): ButtonBuilder {
        this.item = item
        return this
    }

    override fun click(handler: (ClickContext) -> Unit): ButtonBuilder {
        this.onClick = handler
        return this
    }

    override fun suspendClick(handler: suspend ClickContext.() -> Unit): ButtonBuilder {
        this.onSuspendClick = handler
        return this
    }

    override fun executeCommand(vararg commands: String): ButtonBuilder {
        this.consoleCommands.addAll(commands)
        return this
    }

    override fun makePlayerExecuteCommand(vararg commands: String): ButtonBuilder {
        this.playerCommands.addAll(commands)
        return this
    }

    override fun cooldown(policy: CooldownPolicy): ButtonBuilder {
        this.cooldown = policy
        return this
    }

    override fun cooldown(
        delayMs: Long,
        freezeMs: Long,
        onCooldown: ((ClickContext) -> Unit)?
    ): ButtonBuilder {
        this.cooldown = CooldownPolicy(delayMs = delayMs, onCooldown = onCooldown, freezeMs = freezeMs)
        return this
    }

    override fun executionThread(thread: ClickExecutionThread): ButtonBuilder {
        this.executionThread = thread
        return this
    }

    override fun build(): Button {
        return Button(
            item = item,
            onClick = onClick,
            onSuspendClick = onSuspendClick,
            cooldown = cooldown,
            consoleCommands = consoleCommands.toList(),
            playerCommands = playerCommands.toList(),
            executionThread = executionThread
        )
    }
}
