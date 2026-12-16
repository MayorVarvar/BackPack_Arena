package dev.backpackarena.plugin.gui

import io.papermc.paper.event.player.AsyncChatEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Ввод строки через чат (в окне сундука нет поля ввода): меню закрывается, игрок пишет текст,
 * сообщение не уходит в общий чат, ответ возвращается в главном потоке. «-» или «отмена» —
 * отменить. Через [TIMEOUT_TICKS] запрос сам снимается.
 */
class ChatPrompt(private val plugin: Plugin) : Listener {

    private class Pending(val onAnswer: (String?) -> Unit, val id: Long)

    private val pending = ConcurrentHashMap<UUID, Pending>()
    private var counter = 0L

    /** Закрывает меню и ждёт ответа; [onAnswer] получает текст или null (отмена). */
    fun ask(player: Player, question: String, onAnswer: (String?) -> Unit) {
        val id = ++counter
        pending[player.uniqueId] = Pending(onAnswer, id)
        player.closeInventory()
        Msg.info(player, question)
        Msg.info(player, "Напишите в чат (сообщение увидите только вы). «-» — отмена.")
        Bukkit.getScheduler().runTaskLater(plugin, Runnable {
            val p = pending[player.uniqueId]
            if (p != null && p.id == id) {
                pending.remove(player.uniqueId)
                if (player.isOnline) Msg.bar(player, "Ввод отменён: время вышло", Palette.MUTED)
            }
        }, TIMEOUT_TICKS)
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onChat(event: AsyncChatEvent) {
        val p = pending.remove(event.player.uniqueId) ?: return
        event.isCancelled = true
        val text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim()
        val answer = if (text == "-" || text.equals("отмена", ignoreCase = true)) null else text.take(40)
        Bukkit.getScheduler().runTask(plugin, Runnable {
            if (event.player.isOnline) p.onAnswer(answer)
        })
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        pending.remove(event.player.uniqueId)
    }

    companion object {
        const val TIMEOUT_TICKS = 20L * 60

        /** Один на плагин; задаётся при включении. */
        @JvmStatic
        lateinit var instance: ChatPrompt
    }
}
