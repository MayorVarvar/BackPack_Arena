package dev.backpackarena.plugin.gui;

import com.google.gson.Gson;
import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.combat.engine.BattleForecast;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.run.RunDecisions;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.ui.TacticsView;
import dev.backpackarena.ui.TacticsView.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import static dev.backpackarena.ui.TacticsView.*;

/** Обычный инвентарь для Paper. Fabric рисует шкалу по тому же снимку и нажимает те же слоты. */
public final class TacticsMenu extends Menu {
    private static final Gson JSON = new Gson();
    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private final TacticsView view;
    private final RunDecisions.Choice choice;
    private boolean handled;

    public TacticsMenu(BackpackArenaPlugin plugin, Player player, PlayerSession session, int page) {
        this(plugin, player, session, describe(session.run(), page));
    }

    private TacticsMenu(BackpackArenaPlugin plugin, Player player, PlayerSession session, TacticsView view) {
        super(player, 6, Component.text(view.title(), Palette.GOLD)
                .insertion(MARKER + JSON.toJson(view)), null, Layout.CUSTOM);
        this.plugin = plugin;
        this.session = session;
        this.view = view;
        this.choice = session.run().decisions().pending();
    }

    private static TacticsView pair(String title, String subtitle, RunState run, Card left, Card right) {
        return new TacticsView(run.decisions().pending().name(), run.round(), title, subtitle,
                List.of(left, right), List.of(), List.of(), 0, 0, 1, 0, 0, 0);
    }

    private static Card route(RunDecisions.Route route) {
        boolean safe = route.armor > 0;
        return new Card(safe ? "shield" : "fortress_gate", route.title, safe ? "Защита" : "Испытание",
                safe ? "Вы получаете +" + route.armor + " брони" : "У бота +" + route.enemyArmor + " брони",
                "За победу +" + route.gold + " зол.");
    }

    static TacticsView describe(RunState run, int page) {
        var choice = run.decisions().pending();
        if (choice == null) return forecast(run, page);
        return switch (choice) {
            case ROUTE -> pair("Развилка забега", "Выберите условия четвёртого боя и награду за победу", run,
                    route(RunDecisions.Route.PASS), route(RunDecisions.Route.CITADEL));
            case ELEMENT -> pair("Специализация Эльмы", "Смена стихий продолжается. Усиление действует до конца забега", run,
                    new Card("flame_staff", "Усиленный огонь", "Ожог", "+1 к наложению ожога", "Урон со временем"),
                    new Card("frost_crystal", "Усиленный лёд", "Холод", "+1 к наложению холода", "Замедление врага"));
            case SHIELD -> pair("Выберите щит", "Щит + кактус  ·  Оба предмета пойдут на один щит", run,
                    new Card("spiked_shield", "Колючий щит", "Ответный урон", "25 брони и 3 шипа", "40% шанс блока 5 урона"),
                    new Card("reinforced_shield", "Усиленный щит", "Защита", "40 брони", "40% шанс блока 7 урона"));
        };
    }

    private static TacticsView forecast(RunState run, int requested) {
        FighterSpec spec = FighterSpec.of(run);
        BattleForecast forecast = BattleForecast.calculate(spec, run.content().combat());
        List<PlacedPiece> items = run.grid().items();
        int pages = Math.max(1, (items.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.clamp(requested, 0, pages - 1);
        List<Row> rows = new ArrayList<>();
        var all = forecast.events();
        for (int i = page * PAGE_SIZE; i < Math.min(items.size(), (page + 1) * PAGE_SIZE); i++) {
            var piece = items.get(i);
            var def = spec.items().get(i);
            var points = new ArrayList<Point>();
            boolean start = def.effects().stream().anyMatch(f -> f.trigger() == EffectDef.Trigger.START);
            if (start) points.add(new Point(spec.delay(i), 0));
            for (var event : all) if (event.index() == i)
                points.add(new Point(event.time(), event.missing()));
            String first;
            if (!points.isEmpty()) first = fmt(points.getFirst().time()) + " с";
            else if (def.weapon() != null || def.effects().stream().anyMatch(f -> f.trigger() == EffectDef.Trigger.TIMER))
                first = ">10 с";
            else first = def.effects().isEmpty() ? "Пассивно" : "По событию";
            rows.add(new Row(def.id(), def.name(), (char)('A' + piece.x()) + Integer.toString(piece.y()+1),
                    piece.item().delaySteps(), first, points));
        }
        var fails = all.stream().filter(a -> a.missing() > 1e-8).toList();
        var route = run.decisions().route();
        var element = run.decisions().element();
        String note = run.hero().name();
        if (route != null) note += "  ·  " + route.title + "  ·  " + route(route).effect() + "  ·  +" + route.gold + " зол.";
        if (element != null) note += element == RunDecisions.Element.FIRE ? "  ·  Ожог +1" : "  ·  Холод +1";
        return new TacticsView("PLAN", run.round(), "Подготовка к бою", note, List.of(), rows,
                forecast.levels(), forecast.capacity(), page, pages, fails.size(),
                fails.isEmpty() ? 0 : fails.getFirst().time(), fails.isEmpty() ? 0 : fails.getFirst().missing());
    }

    private static String fmt(double n) {
        return String.format(Locale.ROOT, "%.2f", n).replaceAll("0+$", "").replaceAll("[.]$", "").replace('.', ',');
    }

    @Override protected void draw() {
        var inv = getInventory();
        Palette.fill(inv, Palette.PANEL);
        if (choice != null) {
            for (int i = 0; i < 2; i++) {
                Card card = view.cards().get(i);
                inv.setItem(i == 0 ? LEFT : RIGHT, ItemRenderer.button(card.icon(), Material.BOOK,
                        card.name(), Palette.GOLD, view.subtitle(), card.effect(), card.reward(), "ЛКМ — выбрать"));
            }
            return;
        }
        for (int i = 0; i < view.rows().size(); i++) {
            Row row = view.rows().get(i);
            var lore = new ArrayList<String>();
            lore.add("Первое срабатывание: " + row.first());
            lore.add("Задержка: " + fmt(row.steps() * 0.5) + " с");
            for (Point p : row.events()) lore.add(fmt(p.time()) + " с" +
                    (p.missing() > 1e-8 ? " · не хватает " + fmt(p.missing()) : " · готово"));
            inv.setItem(i*9+1, ItemRenderer.button(row.icon(), Material.CLOCK,
                    row.cell() + " · " + row.name(), Palette.GOLD, lore.toArray(String[]::new)));
            inv.setItem(i*9+5, ItemRenderer.button(Material.RED_DYE, "−0,5 с", Palette.RED));
            inv.setItem(i*9+7, ItemRenderer.button(Material.LIME_DYE, "+0,5 с", Palette.GREEN));
        }
        inv.setItem(BACK, ItemRenderer.button(Material.CHEST, "К рюкзаку", Palette.TEXT));
        inv.setItem(RESET, ItemRenderer.button(Material.CLOCK, "Сбросить задержки", Palette.GOLD));
        if (view.page()>0) inv.setItem(PREVIOUS, ItemRenderer.button(Material.ARROW, "Назад", Palette.TEXT));
        if (view.page()+1<view.pages()) inv.setItem(NEXT, ItemRenderer.button(Material.ARROW, "Далее", Palette.TEXT));
        inv.setItem(START, ItemRenderer.button(Material.EMERALD, "Начать бой", Palette.GREEN, view.subtitle(),
                "Нехватка выносливости за 10 с: " + view.failures() + " атак"));
    }

    @Override public void clickTop(int slot, InventoryClickEvent event) {
        if (handled || session.ready() || session.inBattle() || session.match().ended()
                || plugin.sessions().get(viewer) != session || session.run().decisions().pending() != choice) return;
        var run = session.run();
        if (choice != null) {
            if (slot != LEFT && slot != RIGHT) return;
            handled = true;
            String selected = run.decisions().choose(choice, slot == RIGHT);
            Msg.good(viewer, "Выбрано: " + selected);
            plugin.matches().menus().openShop(viewer);
            return;
        }
        int page = view.page();
        if (slot == START) {
            handled = true;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (viewer.getOpenInventory().getTopInventory().getHolder(false) == this)
                    plugin.matches().battles().confirm(viewer);
            });
            return;
        }
        if (slot == BACK) {
            handled = true;
            plugin.matches().menus().openBackpack(viewer);
            return;
        }
        if (slot == RESET) run.grid().items().forEach(p -> p.item().setDelaySteps(0));
        else if (slot == PREVIOUS && page > 0) page--;
        else if (slot == NEXT && page + 1 < view.pages()) page++;
        else if (slot / 9 < view.rows().size() && (slot % 9 == 5 || slot % 9 == 7)) {
            var item = run.grid().items().get(page*PAGE_SIZE + slot/9).item();
            item.setDelaySteps(item.delaySteps() + (slot % 9 == 5 ? -1 : 1));
        } else return;
        handled = true;
        plugin.matches().menus().plan(viewer, page);
    }

    @Override public void onClose() {
        if (!handled && session.run().decisions().pending() != null) plugin.matches().menus().openShop(viewer);
    }
}
