import com.android.build.api.dsl.LibraryExtension
import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.project

plugins {
    id("sdo.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

extensions.configure<DetektExtension> {
    buildUponDefaultConfig = true
    config.setFrom(
        rootProject.file("config/detekt/detekt.yml"),
        rootProject.file("config/detekt/detekt-compose.yml"),
    )
    baseline.set(file("detekt-baseline.xml"))
}

extensions.configure<LibraryExtension> {
    buildFeatures {
        compose = true
    }
}

dependencies {
    add("implementation", project(":core:domain"))
    add("implementation", project(":core:designsystem"))
    add("implementation", project(":core:ui"))
    add("implementation", platform(libs.findLibrary("androidx-compose-bom").get()))
    add("implementation", libs.findLibrary("androidx-activity-compose").get())
    add("implementation", libs.findLibrary("androidx-lifecycle-runtime-compose").get())
    add("implementation", libs.findLibrary("androidx-lifecycle-viewmodel-compose").get())
    add("implementation", libs.findLibrary("androidx-lifecycle-viewmodel-ktx").get())
    add("debugImplementation", libs.findLibrary("androidx-compose-ui-tooling").get())
    add("testImplementation", libs.findLibrary("junit").get())
    add("detektPlugins", libs.findLibrary("compose-rules-detekt").get())
}
