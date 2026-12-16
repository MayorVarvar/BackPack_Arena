# BackpackArena для Minecraft Java 1.21.4

Режим с рюкзаком 6×9, магазином и автоматическими боями. В личном инвентаре есть экипировка, крафт 2×2 и панель быстрого доступа. Четыре героя меняют позы при атаке и применении способностей.

## Установка

1. Установите Java 21 и Paper 1.21.4. Скопируйте [BackpackArena-0.3.0.jar](backpack-arena/dist/BackpackArena-0.3.0.jar) в папку `plugins` остановленного сервера. Оставьте одну версию плагина.
2. Установите Fabric Loader и Fabric API для Minecraft 1.21.4. Скопируйте [BackpackArena-client-1.21.4.jar](backpack-arena/dist/BackpackArena-client-1.21.4.jar) в `mods` клиента.
3. Запустите сервер и примите ресурс-пак при подключении. Плагин содержит [BackpackArena-pack.zip](backpack-arena/dist/BackpackArena-pack.zip). При внешней раздаче обновите ZIP и ссылку в настройках сервера.
4. Нажмите **E** и выберите «Лагерь» или введите `/ba`. Для игры с ботом выберите «Тренировка» → «Играть». В магазине откройте «В бой!» → «Начать бой».

## Проект

- [Сервер Paper](backpack-arena/README.md), [мод Fabric](backpack-arena-client) и [общий код](shared).
- [Управление инвентарём](backpack-arena/docs/inventory-ru.md), [герои](backpack-arena/docs/heroes-ru.md) и [подготовка к бою](backpack-arena/docs/tactics-ru.md).
- [Каталог предметов Godot](BackpackArena-Godot/README-RU.txt) и [студия героев](studio/README-RU.md). В Godot 4.7.2 откройте нужный project.godot и нажмите F5.

## Сборка

В Windows запустите `build.bat` из корня проекта. Для Linux и macOS выполните следующие команды с JDK 21.

```sh
(cd backpack-arena && ./gradlew build)
(cd backpack-arena-client && ./gradlew build)
```

Готовые JAR и ZIP появятся в [backpack-arena/dist](backpack-arena/dist). Конфигурация по умолчанию находится в [ресурсах плагина](backpack-arena/src/main/resources/config.yml). При обновлении действующего сервера сохраните настройки, миры и базу игроков.
