package dev.backpackarena.core.quest;

import dev.backpackarena.core.model.GiftDef;
import dev.backpackarena.core.quest.QuestConfig.Event;
import dev.backpackarena.core.quest.QuestConfig.QuestDef;
import dev.backpackarena.core.quest.QuestConfig.QuestReward;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Квесты игрока: задания на сегодня, опыт и забранные уровни сезона, прогресс испытаний, жетоны
 * и уровни даров. Награды не начисляет сам — возвращает их в {@link Claim}, опыт сезона и жетоны
 * даров из наград добавляет сразу. Смена дня выдаёт новые задания, смена сезона (id в quests.yml)
 * обнуляет сезон: опыт, испытания, жетоны и уровни даров.
 */
public final class QuestBook {

    public enum Result { OK, NOT_READY, ALREADY_CLAIMED, UNKNOWN }

    /** Жетонов за один уровень дара. */
    public static final int GIFT_UPGRADE_COST = 1;

    public record Claim(Result result, QuestReward reward) {

        static Claim of(Result r) {
            return new Claim(r, QuestReward.NONE);
        }
    }

    private String day = "";
    private final List<String> tasks = new ArrayList<>();
    private final Map<String, Integer> taskProgress = new LinkedHashMap<>();
    private final Set<String> tasksClaimed = new LinkedHashSet<>();

    private String season = "";
    private int seasonXp;
    private final Set<Integer> levelsClaimed = new LinkedHashSet<>();
    private final Map<String, Integer> challengeProgress = new LinkedHashMap<>();
    private final Set<String> challengesClaimed = new LinkedHashSet<>();
    private int giftTokens;
    private final Map<String, Integer> giftLevels = new LinkedHashMap<>();

    public QuestBook copy() {
        return decode(encode());
    }

    // ---------------------------------------------------------------- день и сезон

    /** Новый день — новые задания: свой набор у каждого игрока ({@code salt}), один и тот же весь день. */
    public void rollDay(QuestConfig cfg, String today, long salt) {
        rollSeason(cfg);
        if (today.equals(day)) return;
        day = today;
        tasks.clear();
        taskProgress.clear();
        tasksClaimed.clear();
        List<QuestDef> pool = new ArrayList<>(cfg.daily());
        Collections.shuffle(pool, new Random(today.hashCode() * 31L + salt));
        for (int i = 0; i < Math.min(cfg.tasksPerDay(), pool.size()); i++) {
            tasks.add(pool.get(i).id());
        }
    }

    private void rollSeason(QuestConfig cfg) {
        if (cfg.season().id().equals(season)) return;
        season = cfg.season().id();
        seasonXp = 0;
        levelsClaimed.clear();
        challengeProgress.clear();
        challengesClaimed.clear();
        giftTokens = 0;
        giftLevels.clear();
    }

    // ---------------------------------------------------------------- события

    /** Засчитывает {@code amount} событий в задания дня и испытания сезона. */
    public void record(QuestConfig cfg, Event event, int amount, String today, long salt) {
        if (amount <= 0) return;
        rollDay(cfg, today, salt);
        for (String id : tasks) {
            QuestDef d = cfg.dailyDef(id);
            if (d != null && d.event() == event) {
                taskProgress.put(id, Math.min(d.target(), progress(id) + amount));
            }
        }
        for (QuestDef d : cfg.challenges()) {
            if (d.event() == event) {
                challengeProgress.put(d.id(), Math.min(d.target(), challengeProgress(d.id()) + amount));
            }
        }
    }

    /** Итог матча: события матча и опыт сезона за матч и выигранные бои. */
    public void recordMatch(QuestConfig cfg, int roundWins, boolean fullRun, int trophies, int bought, int crafted,
                            String today, long salt) {
        recordMatch(cfg, roundWins, fullRun, trophies, bought, crafted, 0, 0, today, salt);
    }

    /** То же, плюс выбранные за матч дары и реликвии. */
    public void recordMatch(QuestConfig cfg, int roundWins, boolean fullRun, int trophies, int bought, int crafted,
                            int giftsPicked, int relicsPicked, String today, long salt) {
        record(cfg, Event.PICK_GIFT, giftsPicked, today, salt);
        record(cfg, Event.PICK_RELIC, relicsPicked, today, salt);
        record(cfg, Event.PLAY_MATCH, 1, today, salt);
        record(cfg, Event.WIN_ROUND, roundWins, today, salt);
        record(cfg, Event.FULL_RUN, fullRun ? 1 : 0, today, salt);
        record(cfg, Event.EARN_TROPHIES, trophies, today, salt);
        record(cfg, Event.BUY_ITEM, bought, today, salt);
        record(cfg, Event.CRAFT_ITEM, crafted, today, salt);
        seasonXp += cfg.season().matchXp() + roundWins * cfg.season().winXp();
    }

    // ---------------------------------------------------------------- награды

    public Claim claimTask(QuestConfig cfg, String id, String today, long salt) {
        rollDay(cfg, today, salt);
        QuestDef d = cfg.dailyDef(id);
        if (d == null || !tasks.contains(id)) return Claim.of(Result.UNKNOWN);
        if (tasksClaimed.contains(id)) return Claim.of(Result.ALREADY_CLAIMED);
        if (progress(id) < d.target()) return Claim.of(Result.NOT_READY);
        tasksClaimed.add(id);
        return grant(d.reward());
    }

    public Claim claimChallenge(QuestConfig cfg, String id) {
        rollSeason(cfg);
        QuestDef d = cfg.challenge(id);
        if (d == null) return Claim.of(Result.UNKNOWN);
        if (challengesClaimed.contains(id)) return Claim.of(Result.ALREADY_CLAIMED);
        if (challengeProgress(id) < d.target()) return Claim.of(Result.NOT_READY);
        challengesClaimed.add(id);
        return grant(d.reward());
    }

    /** Награда уровня сезона {@code level} (с 1). */
    public Claim claimLevel(QuestConfig cfg, int level) {
        rollSeason(cfg);
        QuestConfig.Season s = cfg.season();
        if (level < 1 || level > s.levels().size()) return Claim.of(Result.UNKNOWN);
        if (levelsClaimed.contains(level)) return Claim.of(Result.ALREADY_CLAIMED);
        if (s.level(seasonXp) < level) return Claim.of(Result.NOT_READY);
        levelsClaimed.add(level);
        return new Claim(Result.OK, s.levels().get(level - 1));
    }

    // ---------------------------------------------------------------- дары

    /** Жетонов даров на руках (в текущем сезоне). */
    public int giftTokens(QuestConfig cfg) {
        return cfg.season().id().equals(season) ? giftTokens : 0;
    }

    /** Уровень дара в текущем сезоне: с начала сезона каждый дар 1-го уровня. */
    public int giftLevel(QuestConfig cfg, String giftId) {
        return cfg.season().id().equals(season) ? Math.max(1, giftLevels.getOrDefault(giftId, 1)) : 1;
    }

    /** Уровни улучшенных даров текущего сезона — с ними игрок входит в матч. */
    public Map<String, Integer> giftLevels(QuestConfig cfg) {
        return cfg.season().id().equals(season) ? Map.copyOf(giftLevels) : Map.of();
    }

    /**
     * Поднимает дар на уровень за {@link #GIFT_UPGRADE_COST} жетон: OK, NOT_READY — нет жетонов,
     * ALREADY_CLAIMED — дар уже на максимуме, UNKNOWN — нет такого дара.
     */
    public Result upgradeGift(QuestConfig cfg, GiftDef gift) {
        rollSeason(cfg);
        if (gift == null) return Result.UNKNOWN;
        int level = giftLevel(cfg, gift.id());
        if (level >= gift.maxLevel()) return Result.ALREADY_CLAIMED;
        if (giftTokens < GIFT_UPGRADE_COST) return Result.NOT_READY;
        giftTokens -= GIFT_UPGRADE_COST;
        giftLevels.put(gift.id(), level + 1);
        return Result.OK;
    }

    private Claim grant(QuestReward r) {
        seasonXp += r.seasonXp();
        giftTokens += r.giftTokens();
        return new Claim(Result.OK, r);
    }

    // ---------------------------------------------------------------- состояние

    public List<String> tasks() {
        return List.copyOf(tasks);
    }

    public int progress(String taskId) {
        return taskProgress.getOrDefault(taskId, 0);
    }

    public boolean taskClaimed(String taskId) {
        return tasksClaimed.contains(taskId);
    }

    public int challengeProgress(String id) {
        return challengeProgress.getOrDefault(id, 0);
    }

    public boolean challengeClaimed(String id) {
        return challengesClaimed.contains(id);
    }

    public int challengesDone() {
        return challengesClaimed.size();
    }

    public int seasonXp() {
        return seasonXp;
    }

    public boolean levelClaimed(int level) {
        return levelsClaimed.contains(level);
    }

    /** Сколько наград ждёт получения (для подсказки на плитках меню). */
    public int readyCount(QuestConfig cfg) {
        int n = 0;
        for (String id : tasks) {
            QuestDef d = cfg.dailyDef(id);
            if (d != null && !tasksClaimed.contains(id) && progress(id) >= d.target()) {
                n++;
            }
        }
        for (QuestDef d : cfg.challenges()) {
            if (!challengesClaimed.contains(d.id()) && challengeProgress(d.id()) >= d.target()) {
                n++;
            }
        }
        return n;
    }

    public int levelsReady(QuestConfig cfg) {
        int n = 0;
        for (int l = 1; l <= cfg.season().level(seasonXp); l++) {
            if (!levelsClaimed.contains(l)) {
                n++;
            }
        }
        return n;
    }

    // ---------------------------------------------------------------- хранение

    public String encode() {
        return "day=" + day + ";tasks=" + String.join(",", tasks) + ";tp=" + map(taskProgress)
                + ";tc=" + String.join(",", tasksClaimed) + ";season=" + season + ";sxp=" + seasonXp
                + ";lc=" + String.join(",", levelsClaimed.stream().map(String::valueOf).toList())
                + ";cp=" + map(challengeProgress) + ";cc=" + String.join(",", challengesClaimed)
                + ";tok=" + giftTokens + ";gl=" + map(giftLevels);
    }

    private static String map(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder();
        m.forEach((k, v) -> sb.append(sb.isEmpty() ? "" : ",").append(k).append(':').append(v));
        return sb.toString();
    }

    public static QuestBook decode(String text) {
        QuestBook b = new QuestBook();
        if (text == null || text.isBlank()) return b;
        for (String part : text.split(";")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            String k = part.substring(0, eq);
            String v = part.substring(eq + 1);
            try {
                switch (k) {
                    case "day" -> b.day = v;
                    case "tasks" -> b.tasks.addAll(list(v));
                    case "tp" -> readMap(v, b.taskProgress);
                    case "tc" -> b.tasksClaimed.addAll(list(v));
                    case "season" -> b.season = v;
                    case "sxp" -> b.seasonXp = Integer.parseInt(v);
                    case "lc" -> list(v).forEach(s -> b.levelsClaimed.add(Integer.parseInt(s)));
                    case "cp" -> readMap(v, b.challengeProgress);
                    case "cc" -> b.challengesClaimed.addAll(list(v));
                    case "tok" -> b.giftTokens = Integer.parseInt(v);
                    case "gl" -> readMap(v, b.giftLevels);
                    default -> {
                    }
                }
            } catch (NumberFormatException ignored) {
                // повреждённое поле — остальное читаем
            }
        }
        return b;
    }

    private static List<String> list(String v) {
        List<String> out = new ArrayList<>();
        for (String s : v.split(",")) {
            if (!s.isBlank()) {
                out.add(s);
            }
        }
        return out;
    }

    private static void readMap(String v, Map<String, Integer> into) {
        for (String s : list(v)) {
            String[] kv = s.split(":");
            if (kv.length == 2) {
                into.put(kv[0], Integer.parseInt(kv[1]));
            }
        }
    }
}
