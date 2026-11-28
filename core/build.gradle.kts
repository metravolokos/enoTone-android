plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}
android {
    // Preserves the former :core:ui namespace; the merged module owns the design resources.
    namespace = "app.enotone.core"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
    // Robolectric migration helper reads the committed v1–v7 schema as debug assets.
    sourceSets.getByName("debug").assets.srcDir("schemas")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Room (former :core:database).
    api(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    // WebDAV (former :core:network).
    implementation(libs.ktor.client.cio)
    // Compose UI (former :core:ui).
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    // Размытие под полоской прокрутки (ADR-0086, решение владельца 2026-11-14); наружу не экспортируется.
    implementation(libs.haze)
    implementation(libs.compose.ui.tooling.preview)
    // Общие модели и корутины (former :core:model).
    implementation(libs.coroutines.android)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.androidx.test.espresso.core)
    testImplementation(libs.room.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.okhttp.mockwebserver) {
        exclude(group = "com.squareup.okhttp3", module = "okhttp")
    }
    testImplementation(libs.okhttp.jvm)
    debugImplementation(libs.compose.ui.test.manifest)
}
ksp {
    // Room schemas must be checked in once generated and validated by CI.
    arg("room.schemaLocation", file("schemas").absolutePath)
}
