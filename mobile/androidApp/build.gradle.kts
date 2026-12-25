plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "org.cenanaec.android"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig {
        applicationId = "org.cenanaec.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        resValue("string", "cena_api_base_url", providers.gradleProperty("cenaApiBaseUrl").orElse("").get())
        resValue("string", "cena_api_user_id", providers.gradleProperty("cenaApiUserId").orElse("member-1").get())
        resValue("string", "cena_api_team_id", providers.gradleProperty("cenaApiTeamId").orElse("worship").get())
        resValue("string", "cena_api_role", providers.gradleProperty("cenaApiRole").orElse("MEMBER").get())
        resValue("string", "cena_entra_client_id", providers.gradleProperty("cenaEntraClientId").orElse("").get())
    }
    buildFeatures {
        compose = true
        resValues = true
    }
    buildTypes.getByName("debug") {
        resValue("string", "cena_api_base_url", providers.gradleProperty("cenaApiBaseUrl").orElse("http://10.0.2.2:5196").get())
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":composeApp"))
    implementation(libs.androidx.activity.compose)
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.compose.foundation)
    androidTestImplementation(libs.compose.material3)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
