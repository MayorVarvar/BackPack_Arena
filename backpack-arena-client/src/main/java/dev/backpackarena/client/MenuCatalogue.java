package dev.backpackarena.client;

import java.util.Set;

/** Группы карточек. Клик по карточке всегда уходит в исходный слот серверного меню. */
final class MenuCatalogue {
    private static final String NAV = "Навигация";
    private static final String WALLET = "Кошелёк";
    private static final String CATALOGUE = "Каталог";
    private static final String FILTERS = "Фильтры";
    private static final String CONTENT = "Содержание";

    private MenuCatalogue() {}

    static String section(String kind, int slot) {
        return switch (kind) {
            case "MainMenu" -> {
                if (slot >= 45) yield WALLET;
                if (slot < 9) yield NAV;
                yield slot < 18 ? "Лагерь" : "Ваш герой";
            }
            case "ProfileMenu" -> switch (slot / 9) {
                case 0 -> "Игрок";
                case 1, 2 -> "Статистика";
                case 3 -> "Герои";
                case 4 -> "Разделы";
                default -> NAV;
            };
            case "HeroMenu" -> {
                if (slot >= 45) yield NAV;
                if ((slot < 27 && slot % 9 >= 4) || between(slot, 36, 44)) yield "О герое";
                yield "Выбор героя";
            }
            case "CollectionsMenu", "UpgradeMenu", "CollectionsHeroesMenu" -> {
                if (slot >= 45) yield NAV;
                if (slot < 9) yield WALLET;
                if (slot <= 17) yield "Разделы";
                // В коллекции героев нижний ряд также занят карточками.
                if (slot < 36 || kind.equals("CollectionsHeroesMenu")) yield CATALOGUE;
                yield slot <= 42 ? FILTERS : "Мастерская";
            }
            case "MetaShopMenu" -> {
                if (slot < 9) yield WALLET;
                if (slot < 27) yield "Сундуки";
                yield slot >= 45 ? NAV : "Товары";
            }
            case "QuestsMenu" -> {
                if (slot >= 45) yield NAV;
                yield slot < 18 ? "Задания" : "Испытания сезона";
            }
            case "AchievementsMenu" -> {
                if (slot >= 45 || slot == 36 || slot == 37) yield NAV;
                if (slot < 6 || slot == 43 || slot == 44) yield FILTERS;
                yield "Достижения";
            }
            case "LeadersMenu" -> {
                if (slot >= 45) yield NAV;
                yield between(slot, 5, 8) || slot >= 41 ? FILTERS : "Рейтинг";
            }
            case "SeasonMenu" -> {
                if (slot >= 45) yield NAV;
                yield between(slot, 9, 35) ? "Награды" : "Прогресс";
            }
            case "ArenasMenu" -> isBack(slot) ? NAV : "Арены";
            case "ArenaItemsMenu" -> slot >= 45 ? NAV : "Предметы арены";
            case "PlayMenu" -> slot == 45 ? NAV : "Режимы игры";
            case "WatchMenu" -> isBack(slot) ? NAV : "Матчи";
            case "BuildsMenu" -> isBack(slot) ? NAV : "Сборки";
            case "HistoryMenu" -> isBack(slot) ? NAV : "Матчи";
            case "ChestsMenu" -> {
                if (isBack(slot)) yield NAV;
                if (slot < 18) yield "Получение";
                yield slot < 27 ? "Мои сундуки" : "Трофеи дня";
            }
            case "ChestOpenMenu" -> isBack(slot) ? NAV : "Награды";
            case "GiftsMenu" -> {
                if (isBack(slot)) yield NAV;
                yield slot < 36 ? "Дары" : "Улучшение";
            }
            case "GiftChoiceMenu" -> "Выбор дара";
            case "UniqueMenu" -> "Выбор предмета";
            case "RelicMenu" -> {
                if (slot >= 45) yield CATALOGUE;
                yield between(slot, 36, 40) ? "Ваши реликвии" : "Выбор реликвии";
            }
            case "DailyOffersMenu", "RarityCardsMenu" -> {
                if (slot >= 45 || slot == 9) yield NAV;
                if (slot < 9) yield WALLET;
                yield kind.equals("DailyOffersMenu") ? "Предложения" : "Карты";
            }
            case "ItemCardMenu" -> {
                if (isBack(slot)) yield NAV;
                if (between(slot / 9, 2, 4) && between(slot % 9, 1, 4)) yield "Форма";
                yield "Предмет";
            }
            case "RecipeMenu" -> slot < 45 ? "Рецепты" : NAV;
            case "ShopMenu" -> {
                if (slot < 9) yield "Раунд";
                if (slot >= 43 || slot == 36 || slot == 37) yield NAV;
                if (between(slot, 38, 41)) yield "Реликвии";
                yield "Товары";
            }
            default -> CONTENT;
        };
    }

    static String preferredSection(String kind) {
        // Секция нужна и тогда, когда сервер прислал только кнопку «Назад».
        int slot = switch (kind) {
            case "CollectionsMenu", "CollectionsHeroesMenu", "UpgradeMenu" -> 18;
            case "ChestsMenu", "GiftChoiceMenu", "UniqueMenu", "RelicMenu",
                    "ChestOpenMenu", "DailyOffersMenu", "RarityCardsMenu" -> 20;
            case "ProfileMenu", "MetaShopMenu", "AchievementsMenu", "SeasonMenu", "ArenaItemsMenu",
                    "WatchMenu", "BuildsMenu", "HistoryMenu", "MainMenu", "ShopMenu" -> 11;
            default -> 0;
        };
        return section(kind, slot);
    }

    static String scenery(String kind) {
        return switch (kind) {
            case "MetaShopMenu", "ChestsMenu", "ChestOpenMenu", "DailyOffersMenu", "ShopMenu" -> "market";
            case "HeroMenu", "UniqueMenu" -> "heroes";
            case "ProfileMenu", "QuestsMenu", "SeasonMenu", "HistoryMenu", "AchievementsMenu",
                    "GiftsMenu", "GiftChoiceMenu" -> "profile";
            case "ArenasMenu", "ArenaItemsMenu", "LeadersMenu", "PlayMenu", "WatchMenu" -> "arenas";
            case "BuildsMenu", "BuildViewMenu", "BackpackMenu" -> "builds";
            case "CollectionsMenu", "CollectionsHeroesMenu", "ItemCardMenu", "RelicMenu" -> "collections";
            case "RecipeMenu" -> "recipes";
            case "UpgradeMenu", "RarityCardsMenu" -> "upgrades";
            default -> "";
        };
    }

    static String empty(String kind) {
        return switch (kind) {
            case "BuildsMenu" -> "Сохранённых сборок пока нет. Во время забега здесь можно сохранить свой рюкзак.";
            case "HistoryMenu" -> "Завершите матч, чтобы увидеть его результат в истории.";
            case "WatchMenu" -> "Сейчас нет матчей для просмотра.";
            case "CollectionsMenu" -> "По этому запросу ничего не найдено. Попробуйте сбросить фильтры.";
            case "CollectionsHeroesMenu" -> "В коллекции пока нет героев.";
            case "UpgradeMenu" -> "Подходящих предметов пока нет. Проверьте карты, монеты и выбранные фильтры.";
            case "AchievementsMenu" -> "В этой категории пока нет достижений.";
            case "ArenaItemsMenu" -> "У этой арены пока нет предметов.";
            case "RecipeMenu" -> "Для этого набора предметов пока нет рецептов.";
            default -> "";
        };
    }

    /** Сюда попадают слоты карточек после исключения пустых ячеек и декоративных панелей. */
    static boolean showEmpty(String kind, Set<Integer> slots) {
        return switch (kind) {
            case "BuildsMenu", "HistoryMenu", "WatchMenu", "AchievementsMenu", "ArenaItemsMenu" ->
                    slots.stream().noneMatch(slot -> between(slot, 9, 35));
            case "CollectionsMenu", "UpgradeMenu" -> slots.stream().noneMatch(slot -> between(slot, 18, 35));
            case "CollectionsHeroesMenu" -> slots.stream().noneMatch(slot -> between(slot, 18, 44));
            case "RecipeMenu" -> slots.stream().noneMatch(slot -> slot < 45 && slot % 9 == 4);
            default -> false;
        };
    }

    private static boolean isBack(int slot) {
        return slot == 45 || slot == 46;
    }

    private static boolean between(int value, int first, int last) {
        return value >= first && value <= last;
    }
}


