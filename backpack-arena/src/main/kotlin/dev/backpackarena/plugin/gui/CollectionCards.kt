package dev.backpackarena.plugin.gui

import dev.backpackarena.core.collection.ArtifactDig
import dev.backpackarena.core.collection.CardDrops
import dev.backpackarena.core.collection.UpgradeCost
import dev.backpackarena.core.content.GameContent
import dev.backpackarena.core.model.ItemDef
import dev.backpackarena.core.model.Rarity
import dev.backpackarena.core.model.RelicDef
import dev.backpackarena.plugin.BackpackArenaPlugin
import dev.backpackarena.plugin.storage.PlayerProfile
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

/** Карточки коллекции: предмет с уровнем и ценой улучшения, артефакт с уровнем и копиями. */
internal class CollectionCards(private val plugin: BackpackArenaPlugin, private val profile: PlayerProfile) {

    private val content get() = plugin.content()

    fun item(d: ItemDef, locked: Set<String>): ItemStack {
        if (d.id() in locked) {
            val a = content.arenas().arenaOf(d.id())
            return ItemRenderer.button("tile_lock", Material.GRAY_DYE, "Закрыто · ${d.rarity().displayName()}", Palette.MUTED,
                if (a == null) "Откроется позже" else "Откроется на арене «${a.name()}» (${a.trophies()} кубков)")
        }
        val up = content.progression().upgrades()
        val lvl = profile.itemLevel(d.id())
        val lines = mutableListOf("Уровень $lvl из ${up.maxLevel()}")
        val cost = upgradeCost(content, profile, d)
        val can = profile.canAfford(cost)
        when {
            d.isBag -> lines += "Сумки не улучшаются"
            cost == null -> lines += "★ Максимальный уровень"
            else -> {
                val have = profile.vault().cards(d.rarity())
                lines += "Карты (${d.rarity().displayName().lowercase()}): $have / ${cost.cards} · монеты: ${cost.coins}"
                lines += if (can) "✔ Можно улучшить до ${lvl + 1} · Shift+ЛКМ" else buildString {
                    append("Не хватает: ")
                    val parts = mutableListOf<String>()
                    if (have < cost.cards) parts += "${cost.cards - have} карт"
                    if (profile.wallet().coins() < cost.coins) parts += "${cost.coins - profile.wallet().coins()} монет"
                    append(parts.joinToString(", "))
                }
            }
        }
        lines += "ЛКМ — карточка предмета"
        val stack = ItemRenderer.item(d.atLevel(lvl, up.bonusPerLevel()), null, -1, false, lines)
        ItemRenderer.amount(stack, lvl)
        return CollectionsMenu.glint(stack, can)
    }

    fun relic(r: RelicDef): ItemStack {
        val rules = content.collection().artifacts
        val lvl = ArtifactDig.level(r, profile.vault(), rules)
        if (lvl <= 0) {
            return ItemRenderer.button("tile_lock", Material.GRAY_DYE, "??? · ${r.rarity().displayName()} артефакт",
                TextColor.color(r.rarity().color()), "Не найден", "Добывается киркой: кнопка «Добыть» внизу")
        }
        val copies = ArtifactDig.effectiveCopies(r, profile.vault(), rules)
        val next = rules.nextLevelCopies(copies)
        val hint = "Уровень $lvl из ${rules.maxLevel} · копий $copies" + (next?.let { " / $it" } ?: " · максимум")
        val stack = ItemCards.relic(r.atLevel(lvl, rules.bonusPerLevel), false, hint)
        ItemRenderer.amount(stack, lvl)
        return stack
    }
}

/** Цена следующего уровня предмета (карты его редкости + монеты); null — сумка или максимум. */
internal fun upgradeCost(content: GameContent, profile: PlayerProfile, d: ItemDef): UpgradeCost? =
    if (d.isBag) null
    else content.collection().upgrade.cost(d.rarity(), profile.itemLevel(d.id()), content.progression().upgrades().maxLevel())

/** «5 редких карт», «1 обычная карта». */
internal fun cardsText(rarity: Rarity, count: Int): String {
    val one = count % 10 == 1 && count % 100 != 11
    val few = count % 10 in 2..4 && count % 100 !in 12..14
    val noun = if (one) "карта" else if (few) "карты" else "карт"
    return "$count ${CardDrops.cardWord(rarity, count)} $noun"
}

/** Как выглядит карта редкости в меню (ванильные предметы — пак не меняется). */
internal fun cardMaterial(rarity: Rarity): Material = when (rarity) {
    Rarity.COMMON -> Material.PAPER
    Rarity.RARE -> Material.LAPIS_LAZULI
    Rarity.EPIC -> Material.AMETHYST_SHARD
    Rarity.LEGENDARY -> Material.GOLD_INGOT
    Rarity.MYTHIC -> Material.REDSTONE
    Rarity.UNIQUE -> Material.NETHER_STAR
}
