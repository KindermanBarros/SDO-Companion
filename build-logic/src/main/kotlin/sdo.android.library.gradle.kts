import com.android.build.api.dsl.LibraryExtension
import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.JavaVersion
import org.gradle.kotlin.dsl.configure
import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
    id("com.android.library")
    id("dev.detekt")
    id("org.jlleitschuh.gradle.ktlint")
}

extensions.configure<KtlintExtension> {
    android.set(true)
}

extensions.configure<DetektExtension> {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    baseline.set(file("detekt-baseline.xml"))
}

extensions.configure<LibraryExtension> {
    compileSdk = 37
    defaultConfig {
        minSdk = 30
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }
}
