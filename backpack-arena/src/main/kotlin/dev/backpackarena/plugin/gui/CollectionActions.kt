package dev.backpackarena.plugin.gui

import dev.backpackarena.core.collection.ArtifactDig
import dev.backpackarena.core.collection.DigResult
import dev.backpackarena.core.model.ItemDef
import dev.backpackarena.core.quest.QuestConfig
import dev.backpackarena.plugin.BackpackArenaPlugin
import dev.backpackarena.plugin.storage.PlayerProfile
import dev.backpackarena.plugin.tutorial.TutorialService
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.ThreadLocalRandom
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.title.Title
import org.bukkit.Sound
import org.bukkit.entity.Player

/** Действия в коллекциях: улучшение предмета картами и добыча артефактов киркой. После успеха меню обновляется. */
internal class CollectionActions(
    private val plugin: BackpackArenaPlugin,
    private val viewer: Player,
    private val profile: PlayerProfile,
    private val refresh: () -> Unit,
) {

    private val content get() = plugin.content()

    fun upgrade(d: ItemDef) {
        val cost = upgradeCost(content, profile, d)
        when {
            d.isBag -> Msg.bar(viewer, "Сумки не улучшаются", Palette.MUTED)
            cost == null -> Msg.bar(viewer, "${d.name()}: уже максимальный уровень", Palette.MUTED)
            !profile.upgradeItem(d.id(), cost) -> {
                Msg.bar(viewer, "Нужно ${cost.cards} карт (${d.rarity().displayName().lowercase()}) и ${cost.coins} монет: " +
                    "у вас ${profile.vault().cards(d.rarity())} и ${profile.wallet().coins()}", Palette.RED)
                viewer.playSound(viewer.location, Sound.ENTITY_VILLAGER_NO, 0.6f, 1f)
            }
            else -> {
                profile.quests().record(content.quests(), QuestConfig.Event.UPGRADE_ITEM, 1, LocalDate.now().toString(),
                    profile.questSalt())
                plugin.database().saveProfile(profile)
                viewer.playSound(viewer.location, Sound.BLOCK_ANVIL_USE, 0.6f, 1.3f)
                Msg.bar(viewer, "${d.name()} → уровень ${profile.itemLevel(d.id())} (−${cost.cards} карт, −${cost.coins} монет)", Palette.LIME)
                plugin.tutorial().on(viewer, TutorialService.Trigger.ITEM_UPGRADED)
                refresh()
            }
        }
    }

    fun dig(times: Int) {
        val rules = content.collection().artifacts
        val results = mutableListOf<DigResult>()
        repeat(times) {
            ArtifactDig.dig(profile.vault(), rules, content.relics().values, ThreadLocalRandom.current())?.let { results += it }
        }
        if (results.isEmpty()) {
            Msg.bar(viewer, "Нужно ${rules.digCost} кирок, у вас ${profile.vault().pickaxes}. Кирки — за матчи и в «Предложениях дня»",
                Palette.RED)
            viewer.playSound(viewer.location, Sound.ENTITY_VILLAGER_NO, 0.6f, 1f)
            return
        }
        profile.quests().record(content.quests(), QuestConfig.Event.DIG_ARTIFACT, results.size, LocalDate.now().toString(),
            profile.questSalt())
        plugin.tutorial().on(viewer, TutorialService.Trigger.ARTIFACT_DUG)
        plugin.database().saveProfile(profile)
        val fresh = results.filter { it.isNew }
        for (r in results) {
            val what = when {
                r.isNew -> "новый артефакт «${r.relic.name()}»!"
                r.levelUp -> "«${r.relic.name()}» — уровень ${r.level}!"
                else -> "«${r.relic.name()}» — копия ${r.copies}" + (rules.nextLevelCopies(r.copies)?.let { " из $it" } ?: "")
            }
            Msg.good(viewer, "Кирка: $what")
        }
        val best = fresh.firstOrNull() ?: results.firstOrNull { it.levelUp }
        if (best != null) {
            viewer.showTitle(Title.title(Component.text(best.relic.name(), TextColor.color(best.relic.rarity().color())),
                Component.text(if (best.isNew) "Новый артефакт — теперь выпадает в матчах" else "Уровень ${best.level}", Palette.SOFT),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1600), Duration.ofMillis(300))))
            viewer.playSound(viewer.location, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f)
        } else {
            viewer.playSound(viewer.location, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 0.8f, 1f)
        }
        refresh()
    }
}
