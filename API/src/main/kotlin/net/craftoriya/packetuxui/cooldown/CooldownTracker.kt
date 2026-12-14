package net.craftoriya.packetuxui.cooldown

import net.craftoriya.packetuxui.types.ClickContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed interface CooldownDecision {
    /** Click is allowed; cooldown timers have been updated. */
    data object Allow : CooldownDecision

    /** Click is on cooldown and within the freeze window; ignore silently. */
    data object Frozen : CooldownDecision

    /** Click is on cooldown; invoke [callback] (if any). Freeze timer has been updated. */
    data class Reject(val callback: ((ClickContext) -> Unit)?) : CooldownDecision
}

/**
 * Thread-safe, per-player cooldown state tracker.
 *
 * Keys are scoped by `(playerUuid, scopeKey)` so shared Menu/Button instances
 * never leak cooldown state between different players.
 */
class CooldownTracker(
    private val clock: () -> Long = System::currentTimeMillis
) {
    private data class CooldownState(
        var expireAt: Long = 0L,
        var freezeUntil: Long = 0L
    )

    private val playerStates = ConcurrentHashMap<UUID, ConcurrentHashMap<Any, CooldownState>>()

    /**
     * Evaluates both [menuPolicy] and [buttonPolicy] for [playerUuid].
     *
     * If either policy is currently active, returns [CooldownDecision.Frozen] or
     * [CooldownDecision.Reject] and updates freeze timers without resetting the main delay.
     * If both allow the click, resets both active delays and returns [CooldownDecision.Allow].
     */
    fun checkAndRecord(
        playerUuid: UUID,
        menuKey: Any,
        menuPolicy: CooldownPolicy,
        buttonKey: Any,
        buttonPolicy: CooldownPolicy
    ): CooldownDecision {
        if (!menuPolicy.isEnabled && !buttonPolicy.isEnabled) {
            return CooldownDecision.Allow
        }

        val states = playerStates.computeIfAbsent(playerUuid) { ConcurrentHashMap() }
        synchronized(states) {
            val now = clock()
            val menuState = if (menuPolicy.isEnabled) states.computeIfAbsent(menuKey) { CooldownState() } else null
            val buttonState = if (buttonPolicy.isEnabled) states.computeIfAbsent(buttonKey) { CooldownState() } else null

            val menuFrozen = menuState != null && now < menuState.freezeUntil
            val buttonFrozen = buttonState != null && now < buttonState.freezeUntil
            if (menuFrozen || buttonFrozen) {
                return CooldownDecision.Frozen
            }

            val menuBlocked = menuState != null && now < menuState.expireAt
            val buttonBlocked = buttonState != null && now < buttonState.expireAt
            if (menuBlocked || buttonBlocked) {
                if (menuBlocked && menuPolicy.freezeMs > 0L) {
                    menuState!!.freezeUntil = now + menuPolicy.freezeMs
                }
                if (buttonBlocked && buttonPolicy.freezeMs > 0L) {
                    buttonState!!.freezeUntil = now + buttonPolicy.freezeMs
                }
                val callback = when {
                    buttonBlocked && menuBlocked ->
                        if (buttonPolicy.delayMs >= menuPolicy.delayMs) {
                            buttonPolicy.onCooldown ?: menuPolicy.onCooldown
                        } else {
                            menuPolicy.onCooldown ?: buttonPolicy.onCooldown
                        }
                    buttonBlocked -> buttonPolicy.onCooldown
                    else -> menuPolicy.onCooldown
                }
                return CooldownDecision.Reject(callback)
            }

            if (menuState != null) {
                menuState.expireAt = now + menuPolicy.delayMs
            }
            if (buttonState != null) {
                buttonState.expireAt = now + buttonPolicy.delayMs
            }
            return CooldownDecision.Allow
        }
    }

    fun clearPlayer(playerUuid: UUID) {
        playerStates.remove(playerUuid)
    }

    fun clearAll() {
        playerStates.clear()
    }
}
