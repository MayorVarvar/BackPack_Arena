package dev.backpackarena.plugin.tutorial

import dev.backpackarena.core.collection.MetaVault
import dev.backpackarena.core.model.Rarity
import dev.backpackarena.plugin.BackpackArenaPlugin
import dev.backpackarena.plugin.gui.Msg
import dev.backpackarena.plugin.gui.Palette
import dev.backpackarena.plugin.match.Match
import dev.backpackarena.plugin.storage.PlayerProfile
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.title.Title
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.time.Duration
import java.util.UUID

/**
 * Обучение в две части.
 *
 * **Матч** — первый тренировочный матч с подсказками: герой, магазин, рюкзак, форма и поворот
 * предмета, рецепты, скорость боя, отсчёт и бой, итоги. Награда — карты (один раз).
 *
 * **Меню** — после этого матча (как «Вы разблокировали!» в мобильных играх): коллекции, улучшение
 * предмета картами и монетами, карты редкостей, кирка и артефакты, предложения дня, задания.
 * На старте выдаётся набор, которого хватает попробовать улучшение и кирку; в конце — самоцветы.
 * Шаг меню хранится в профиле (MetaVault.guide): обучение продолжается после перезахода.
 *
 * Шаг показывается босс-баром, заголовком и подробным пояснением в чате с кнопками. Следующий
 * открывается, когда игрок сам сделал нужное действие (меню и матч сообщают через [on]); если игрок
 * забежал вперёд, обучение догоняет его, а не застревает.
 */
class TutorialService(private val plugin: BackpackArenaPlugin) : Listener {

    /** Действия игрока, о которых сообщают меню и матч. */
    enum class Trigger {
        HERO_PICKED, BOUGHT, BACKPACK_OPENED, PLACED, ROTATED, RECIPES_OPENED, SPEED_CHANGED, FIGHT, BATTLE_END,
        RESULTS_NEXT, COLLECTIONS_OPENED, ITEM_UPGRADED, CARDS_OPENED, ARTIFACTS_OPENED, ARTIFACT_DUG, OFFERS_OPENED,
        QUESTS_OPENED,
    }

    enum class Part(val label: String) { MATCH("Обучение"), MENU("Обучение в меню") }

    private val active = HashMap<UUID, TutorialStep>()
    private val bars = HashMap<UUID, BossBar>()

    fun inTutorial(player: Player): Boolean = active.containsKey(player.uniqueId)

    // ---------------------------------------------------------------- запуск

    /** Обучение на матче: открывает выбор героя для тренировки. */
    fun start(player: Player) {
        if (plugin.sessions().inMatch(player)) {
            Msg.bad(player, "Сначала закончите текущий матч.")
            return
        }
        Msg.good(player, "Обучение: сыграем тренировочный матч против бота — подскажу каждый шаг. " +
            "После матча покажу меню: улучшения, карты, кирку и предложения дня.")
        set(player, TutorialStep.PICK_HERO)
        plugin.matches().openHeroSelect(player, Match.Mode.TRAINING)
    }

    /** Обучение в меню: с начала или с сохранённого шага. Набор выдаётся один раз. */
    fun startMenu(player: Player, restart: Boolean) {
        if (plugin.sessions().inMatch(player)) {
            Msg.bad(player, "Обучение меню — после матча: /ba leave или доиграйте.")
            return
        }
        plugin.database().loadProfile(player.uniqueId, player.name) { profile ->
            if (!player.isOnline) return@loadProfile
            val vault = profile.vault()
            val saved = TutorialStep.entries.firstOrNull { it.part == Part.MENU && it.name == vault.guide }
            if (vault.guide == "" || vault.guide == MENU_PENDING) giveKit(player, profile)
            val step = if (restart || saved == null) TutorialStep.COLLECTIONS else saved
            // повтор после прохождения — без набора и награды: отметка «пройдено» остаётся
            if (vault.guide != MetaVault.GUIDE_DONE) vault.guide = step.name
            plugin.database().saveProfile(profile)
            set(player, step)
        }
    }

    /** /ba tutorial [match|menu|next|stop] */
    fun command(player: Player, arg: String) {
        when (arg.lowercase()) {
            "menu", "меню" -> startMenu(player, true)
            "next", "дальше" -> active[player.uniqueId]?.let { on(player, it.trigger) }
                ?: Msg.bad(player, "Обучение не идёт. /ba tutorial — матч, /ba tutorial menu — меню.")
            "stop", "skip", "стоп" -> skip(player)
            else -> start(player)
        }
    }

    /** Предложение пройти обучение: кнопки в чате. */
    fun offer(player: Player) {
        player.sendMessage(Component.text("Новичок в Backpack Arena? ", Palette.TEXT)
            .append(button("Пройти обучение", "/ba tutorial", "Матч с подсказками, затем меню"))
            .append(Component.text(" — первый матч с подсказками, награда +" +
                plugin.config.getInt("tutorial.reward-cards", 3) + " карты, затем меню.", Palette.SOFT)))
    }

    private fun offerMenu(player: Player) {
        player.sendMessage(Component.text("Новое обучение: ", Palette.TEXT)
            .append(button("Улучшения, карты, кирка", "/ba tutorial menu", "6 шагов по меню"))
            .append(Component.text(" — 6 коротких шагов, стартовый набор и самоцветы в конце. ", Palette.SOFT))
            .append(button("Не надо", "/ba tutorial stop", "Больше не предлагать")))
    }

    // ---------------------------------------------------------------- шаги

    /** Сообщение от меню или матча: ожидаемое (или более позднее) действие открывает следующий шаг. */
    fun on(player: Player, trigger: Trigger) {
        val step = active[player.uniqueId] ?: return
        if (step.part == Part.MENU && trigger == Trigger.HERO_PICKED) {
            hide(player) // обучение меню ждёт конца матча: шаг сохранён в профиле, matchClosed продолжит
            return
        }
        val reached =TutorialStep.entries.firstOrNull { it.part == step.part && it.ordinal >= step.ordinal && it.trigger == trigger }
            ?: return
        val next = TutorialStep.entries.getOrNull(reached.ordinal + 1)?.takeIf { it.part == step.part }
        when {
            next != null -> {
                player.playSound(player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.4f)
                set(player, next)
                if (next.part == Part.MENU) saveGuide(player, next.name)
            }
            step.part == Part.MATCH -> finishMatch(player)
            else -> finishMenu(player)
        }
    }

    private fun set(player: Player, step: TutorialStep) {
        active[player.uniqueId] = step
        val bar = bars.getOrPut(player.uniqueId) {
            BossBar.bossBar(Component.empty(), 0f, BossBar.Color.WHITE, BossBar.Overlay.NOTCHED_10).also(player::showBossBar)
        }
        bar.color(if (step.part == Part.MENU) BossBar.Color.BLUE else BossBar.Color.WHITE)
        bar.name(Component.text("${step.part.label} · шаг ${step.number}/${step.total} · ", Palette.SOFT)
            .append(Component.text(step.title, Palette.GOLD)))
        bar.progress((step.number - 1).toFloat() / step.total)
        val title = if (step.part == Part.MENU) {
            Title.title(Component.text("Новое: " + step.title, Palette.GOLD), Component.text(step.button?.hint ?: "", Palette.SOFT),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2500), Duration.ofMillis(400)))
        } else {
            Title.title(Component.empty(), Component.text(step.title, Palette.GOLD),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1800), Duration.ofMillis(300)))
        }
        player.showTitle(title)
        if (step.part == Part.MENU) player.playSound(player.location, Sound.UI_TOAST_IN, 0.8f, 1.2f)

        player.sendMessage(Component.text("[${step.part.label} ${step.number}/${step.total}] ", Palette.GOLD)
            .append(Component.text(step.title, Palette.TEXT).decoration(TextDecoration.BOLD, true)))
        step.lines.forEach { player.sendMessage(Component.text("  • $it", Palette.SOFT)) }
        var buttons = Component.text("  ")
        step.button?.let { buttons = buttons.append(button(it.label, it.command, it.hint)).append(Component.text("  ")) }
        if (step.skippable) {
            buttons = buttons.append(button("Дальше ▶", "/ba tutorial next", "Пропустить этот шаг")).append(Component.text("  "))
        }
        buttons = buttons.append(button("Пропустить обучение", "/ba tutorial stop", "Можно пройти снова: /ba tutorial"))
        player.sendMessage(buttons)
    }

    private fun finishMatch(player: Player) {
        hide(player)
        val reward = plugin.config.getInt("tutorial.reward-cards", 3)
        val eco = plugin.content().economy()
        player.showTitle(Title.title(Component.text("Матч освоен!", Palette.GREEN),
            Component.text("Цель — ${eco.winsToFinish()} побед, жизней ${eco.lives()}", Palette.SOFT)))
        player.playSound(player.location, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1f)
        plugin.database().loadProfile(player.uniqueId, player.name) { profile ->
            val first = profile.completeTutorial(reward)
            if (profile.vault().guide == "") profile.vault().guide = MENU_PENDING
            plugin.database().saveProfile(profile)
            Msg.good(player, "Основы матча пройдены! Играйте дальше: матч идёт до ${eco.winsToFinish()} побед или пока есть жизни." +
                if (first) " Награда: +$reward карт." else "")
            Msg.info(player, "Дальше в матче: на ${eco.relicRound()}-м раунде — выбор артефакта из ${eco.relicChoices()}, " +
                "на ${eco.uniqueRound()}-м — уникальный предмет. Когда матч закончится, продолжим обучение в меню.")
        }
    }

    private fun finishMenu(player: Player) {
        hide(player)
        val gems = plugin.config.getInt("tutorial.menu-reward-gems", 5)
        plugin.database().loadProfile(player.uniqueId, player.name) { profile ->
            val first = profile.vault().guide != MetaVault.GUIDE_DONE
            profile.vault().guide = MetaVault.GUIDE_DONE
            if (first && gems > 0) profile.addGems(gems)
            plugin.database().saveProfile(profile)
            player.showTitle(Title.title(Component.text("Обучение пройдено!", Palette.GREEN),
                Component.text(if (first && gems > 0) "+$gems самоцветов" else "Удачи на арене", Palette.SOFT)))
            player.playSound(player.location, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1f)
            Msg.good(player, "Обучение пройдено! Вы знаете всё: матч, улучшения, карты, кирку и предложения дня." +
                if (first && gems > 0) " Награда: +$gems самоцветов." else "")
        }
    }

    /** Стартовый набор обучения меню: хватает на первое улучшение обычного предмета и одну добычу. */
    private fun giveKit(player: Player, profile: PlayerProfile) {
        val cards = plugin.config.getInt("tutorial.menu-kit-cards", 5)
        val coins = plugin.config.getInt("tutorial.menu-kit-coins", 60)
        val picks = plugin.config.getInt("tutorial.menu-kit-pickaxes", 10)
        if (cards > 0) profile.vault().addCards(Rarity.COMMON, cards)
        if (coins > 0) profile.wallet().addCoins(coins)
        if (picks > 0) profile.vault().addPickaxes(picks)
        Msg.good(player, "Стартовый набор: +$cards обычных карт, +$coins монет, +$picks кирок — попробуйте улучшение и кирку.")
    }

    private fun skip(player: Player) {
        val step = active[player.uniqueId]
        hide(player)
        plugin.database().loadProfile(player.uniqueId, player.name) { profile ->
            if (step == null || step.part == Part.MENU) {
                if (profile.vault().guide != MetaVault.GUIDE_DONE) {
                    profile.vault().guide = MetaVault.GUIDE_DONE
                    plugin.database().saveProfile(profile)
                }
            }
            Msg.info(player, "Обучение остановлено. Пройти снова: /ba tutorial (матч) или /ba tutorial menu (меню).")
        }
    }

    private fun saveGuide(player: Player, value: String) {
        plugin.database().loadProfile(player.uniqueId, player.name) { profile ->
            if (profile.vault().guide != MetaVault.GUIDE_DONE) {
                profile.vault().guide = value
                plugin.database().saveProfile(profile)
            }
        }
    }

    /** Убирает босс-бар и текущий шаг (выход из матча, с сервера, пропуск). */
    fun stop(player: Player) = hide(player)

    private fun hide(player: Player) {
        active.remove(player.uniqueId)
        bars.remove(player.uniqueId)?.let(player::hideBossBar)
    }

    /**
     * Матч игрока закончился: подсказки матча снимаются; если основы матча пройдены, через пару
     * секунд (игрок уже в лобби) начинается или продолжается обучение в меню.
     */
    fun matchClosed(player: Player) {
        val step = active[player.uniqueId]
        if (step?.part == Part.MATCH) hide(player)
        plugin.server.scheduler.runTaskLater(plugin, Runnable { resumeMenu(player) }, 50L)
    }

    private fun resumeMenu(player: Player) {
        if (!player.isOnline || plugin.sessions().inMatch(player) || active.containsKey(player.uniqueId)) return
        plugin.database().loadProfile(player.uniqueId, player.name) { profile ->
            val guide = profile.vault().guide
            if (!player.isOnline) return@loadProfile
            when {
                guide == MENU_PENDING -> startMenu(player, false)
                TutorialStep.entries.any { it.part == Part.MENU && it.name == guide } -> startMenu(player, false)
            }
        }
    }

    // ---------------------------------------------------------------- события

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        plugin.database().loadProfile(player.uniqueId, player.name) { profile ->
            if (!player.isOnline) return@loadProfile
            val guide = profile.vault().guide
            val offer = plugin.config.getBoolean("tutorial.offer-on-join", true)
            plugin.server.scheduler.runTaskLater(plugin, Runnable {
                if (!player.isOnline || plugin.sessions().inMatch(player)) return@Runnable
                when {
                    guide == MENU_PENDING || TutorialStep.entries.any { it.part == Part.MENU && it.name == guide } -> resumeMenu(player)
                    !profile.tutorialDone() && offer -> offer(player)
                    guide == "" && offer -> offerMenu(player)
                }
            }, 60L)
        }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) = hide(event.player)

    companion object {
        /** Основы матча пройдены — обучение меню начнётся после матча. */
        const val MENU_PENDING = "menu"

        private fun button(label: String, command: String, hint: String): Component =
            Component.text("[$label]", Palette.GREEN).decoration(TextDecoration.BOLD, true)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(Component.text(hint, Palette.TEXT)))
    }
}
