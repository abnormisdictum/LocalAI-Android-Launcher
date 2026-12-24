plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android { buildFeatures { compose = true } }

dependencies {
    api(platform("androidx.compose:compose-bom:2026.12.00"))
    api("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.19.1")
}
