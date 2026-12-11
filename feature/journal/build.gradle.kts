plugins {
    id("sdo.android.feature")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.kinderman.sdo.feature.journal"
}

dependencies {
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
}
