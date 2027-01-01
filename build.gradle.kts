import org.gradle.api.plugins.quality.Checkstyle
import com.gtnewhorizons.retrofuturagradle.minecraft.RunMinecraftTask
import xyz.wagyourtail.jvmdg.gradle.task.DowngradeJar

plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

val projectNotices = files("NOTICE.md", "LICENSE-MIT", "LICENSE-CC", "LICENSE-PATCHOULI", "LICENSE-RHINO")
tasks.named<ProcessResources>("processResources") {
    from(projectNotices) {
        into("META-INF/licenses")
    }
}
tasks.named<Jar>("sourcesJar") {
    from(projectNotices) {
        into("META-INF/licenses")
    }
}
tasks.named<Jar>("jar") {
    manifest.attributes["MixinConfigs"] = "mixins.touhou_little_maid.json"
}

// API classes reference implementation types outside the API jar. Supply their
// compiled definitions so JvmDowngrader can resolve the full type hierarchy.
tasks.named<DowngradeJar>("downgradeApiJar") {
    classpath = classpath.plus(sourceSets.main.get().output.classesDirs)
}

// Vendored third-party code: keep the upstream formatting and skip the
// project's style checks so future re-syncs stay diffable.
configure<com.diffplug.gradle.spotless.SpotlessExtension> {
    java {
        targetExclude(
            "src/main/java/com/github/tartaricacid/touhoulittlemaid/geckolib4/**",
            "src/main/java/com/eliotlash/**",
            "src/main/java/net/geckominecraft/**",
        )
    }
}

tasks.withType<Checkstyle>().configureEach {
    exclude("**/geckolib4/**", "**/eliotlash/**", "**/geckominecraft/**")
}

// Match the renderer stack shipped in GTNH 2.9.0. Keep Angelica confined to
// client runs and reuse GTNHGradle's RFB/modern-Java classpath and JVM options.
val clientRendererRuntime = configurations.create("clientRendererRuntime") {
    isCanBeConsumed = false
}
val clientMixinRuntime = configurations.create("clientMixinRuntime") {
    isCanBeConsumed = false
}
val runClientWithAngelica = providers.gradleProperty("withAngelica")
    .map { it.toBoolean() }
    .getOrElse(true)
val runClientWithLwjglDebug = providers.gradleProperty("lwjglDebug")
    .map { it.toBoolean() }
    .getOrElse(false)

dependencies {
    add(clientRendererRuntime.name, "com.github.GTNewHorizons:Angelica:2.2.43:dev") {
        // The main runtime already supplies GTNHLib. Resolving a second copy
        // in this isolated configuration would cause FML's duplicate-mod screen.
        exclude(group = "com.github.GTNewHorizons", module = "GTNHLib")
    }
    add(clientMixinRuntime.name, "io.github.legacymoddingmc:unimixins:0.3.1:dev")
    add("java17Dependencies", "com.github.GTNewHorizons:lwjgl3ify:3.0.42")
    add("java17PatchDependencies", "com.github.GTNewHorizons:lwjgl3ify:3.0.42:forgePatches") {
        isTransitive = false
    }
}

configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.lwjgl") {
            useVersion("3.4.3")
            because("Match lwjgl3ify 3.0.42 in GTNH 2.9.0")
        }
    }
}

tasks.named<RunMinecraftTask>("runClient") {
    lwjglVersion.set(3)
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(25))
    })
    val modernClient = tasks.named<RunMinecraftTask>("runClient25").get()
    val clientClasspath = modernClient.classpath.minus(clientRendererRuntime)
    classpath = if (runClientWithAngelica) {
        clientClasspath.plus(clientRendererRuntime)
    } else {
        clientClasspath.plus(clientMixinRuntime)
    }
    extraJvmArgs.addAll(modernClient.extraJvmArgs)
    if (runClientWithLwjglDebug) {
        extraJvmArgs.add("-Dorg.lwjgl.util.Debug=true")
    }
    systemProperty("gradlestart.bouncerClient", "com.gtnewhorizons.retrofuturabootstrap.MainStartOnFirstThread")
}

// Keep the explicit modern-Java client tasks consistent with runClient.
listOf("runClient17", "runClient21", "runClient25").forEach { taskName ->
    tasks.named<RunMinecraftTask>(taskName) {
        classpath(clientRendererRuntime)
    }
}
