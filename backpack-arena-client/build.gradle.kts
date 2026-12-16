// Клиентский мод Backpack Arena для Fabric: делает кликабельными кнопки, которые сервер рисует
// заголовком окна вне ячеек (вкладки сверху экрана). Без мода игра идёт как раньше — кнопки в хотбаре.
plugins {
    id("fabric-loom") version "1.11.8"
    java
}

group = "dev.backpackarena"
version = "1.3.0"

val minecraftVersion = "1.21.4"
val loaderVersion = "0.16.14"
val fabricApiVersion = "0.119.4+1.21.4"

base {
    archivesName.set("BackpackArena-client")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

repositories {
    mavenCentral()
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:$loaderVersion")
    modImplementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    compileOnly("org.jetbrains:annotations:26.0.2")
    testCompileOnly("org.jetbrains:annotations:26.0.2")

    testImplementation(platform("org.junit:junit-bom:5.10.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

sourceSets.main { java.srcDir("../shared/src/main/java") }

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}

tasks.processResources {
    // Лагерь доступен сразу при входе, в том числе пока серверный ресурс-пак загружается.
    val campAssets = "assets/backpackarena_client/textures/gui/lobby"
    from("../backpack-arena/design/lobby-camp.png") { into(campAssets) }
    from("../backpack-arena/resourcepack/assets/backpackarena/textures/gui/lobby") { into(campAssets) }
    from("../backpack-arena/resourcepack/assets/backpackarena/textures/item") {
        include("tile_arenas.png", "tile_chests.png", "tile_quests.png", "tile_season.png", "tile_profile.png",
                "tile_cards.png", "tile_watch.png", "tile_tutorial.png", "tile_leaders.png", "tile_shop.png",
                "tile_collections.png", "tile_items.png", "tile_artifacts.png", "tile_gems.png", "ui_gold.png",
                "great_backpack.png", "campfire.png", "ui_heart.png", "ui_craft.png", "reinforced_shield.png")
        into(campAssets)
    }
    inputs.property("version", project.version)
    filteringCharset = "UTF-8"
    filesMatching("fabric.mod.json") {
        expand("version" to project.version)
    }
}

tasks.test {
    useJUnitPlatform()
}

// готовый мод — рядом с плагином и паком, в dist/ плагина: всё для выкладки в одном месте
val copyToDist by tasks.registering(Copy::class) {
    from(tasks.named("remapJar"))
    into(layout.projectDirectory.dir("../backpack-arena/dist"))
    rename { "BackpackArena-client-$minecraftVersion.jar" }
}

tasks.build {
    finalizedBy(copyToDist)
}
