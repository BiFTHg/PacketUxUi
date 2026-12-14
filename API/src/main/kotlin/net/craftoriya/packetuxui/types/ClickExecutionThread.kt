package net.craftoriya.packetuxui.types

/**
 * Defines which thread executes synchronous button click handlers.
 * Suspend click handlers always run in the session's [kotlinx.coroutines.CoroutineScope].
 */
enum class ClickExecutionThread {
    /** Dispatches the click handler onto the Bukkit/Paper main server thread (default, safe for Bukkit API). */
    MAIN_THREAD,

    /** Launches the click handler inside the session's async coroutine scope (safe for DB/IO work). */
    ASYNC,

    /** Executes immediately on the PacketEvents Netty IO thread (use only for lock-free, non-Bukkit work). */
    NETTY
}
