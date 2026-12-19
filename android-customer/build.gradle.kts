plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.kotlin.kapt") version "2.0.21"
    id("com.google.dagger.hilt.android") version "2.52"
}
android {
    namespace = "com.driftmove.mobile"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.driftmove.customer"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
        buildConfigField("String", "WORKSPACE", "\"Customer\"")
        buildConfigField("String", "API_URL", '"' + providers.gradleProperty("apiUrl").orElse("https://drift-move.vercel.app/api/v1/").get() + '"')
        buildConfigField("String", "MAP_STYLE", '"' + providers.gradleProperty("mapStyle").orElse("").get() + '"')
    }
    sourceSets["main"].apply {
        manifest.srcFile("../mobile-shared/src/main/AndroidManifest.xml")
        java.srcDir("../mobile-shared/src/main/java")
        res.srcDir("../mobile-shared/src/main/res")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    implementation("com.google.dagger:hilt-android:2.52")
    kapt("com.google.dagger:hilt-compiler:2.52")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    implementation("org.maplibre.gl:android-sdk:11.11.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    kapt("androidx.room:room-compiler:2.6.1")
}
kapt { correctErrorTypes = true }
