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
    namespace = "com.kinderman.sdo.core.designsystem"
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
    implementation(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.material.icons.extended)
    api(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    detektPlugins(libs.compose.rules.detekt)
}
