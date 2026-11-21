import org.gradle.api.plugins.quality.Checkstyle

plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

// Vendored third-party code: keep the upstream formatting and skip the
// project's style checks so future re-syncs stay diffable.
configure<com.diffplug.gradle.spotless.SpotlessExtension> {
    java {
        targetExclude(
            "src/main/java/com/github/tartaricacid/touhoulittlemaid/geckolib3/**",
            "src/main/java/com/eliotlash/**",
            "src/main/java/net/geckominecraft/**",
        )
    }
}

tasks.withType<Checkstyle>().configureEach {
    exclude("**/geckolib3/**", "**/eliotlash/**", "**/geckominecraft/**")
}
