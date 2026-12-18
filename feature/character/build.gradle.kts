plugins {
    id("sdo.android.feature")
}

android {
    namespace = "com.kinderman.sdo.feature.character"
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
}
