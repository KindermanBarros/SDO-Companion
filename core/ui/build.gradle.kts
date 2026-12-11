plugins {
    id("org.jlleitschuh.gradle.ktlint")
    id("dev.detekt")
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

ktlint {
    android.set(true)
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(
        rootProject.file("config/detekt/detekt.yml"),
        rootProject.file("config/detekt/detekt-compose.yml"),
    )
    baseline.set(file("detekt-baseline.xml"))
}

android {
    namespace = "com.kinderman.sdo.core.ui"
    compileSdk = 37
    defaultConfig {
        minSdk = 30
    }
    buildFeatures {
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }
}

dependencies {
    api(project(":core:designsystem"))
    implementation(project(":core:domain"))
    implementation(platform(libs.androidx.compose.bom))
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    detektPlugins(libs.compose.rules.detekt)
}
