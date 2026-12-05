plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.aistudio.rafeeq.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.rafeeq.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Supabase config is injected from local.properties / CI secrets.
        // The anon key is a credential: never hardcode it, never log it.
        val supabaseUrl: String = (project.findProperty("SUPABASE_URL") as String?)
            ?: "https://jobugefmtkuoboyfhmjq.supabase.co"
        val supabaseAnonKey: String = (project.findProperty("SUPABASE_ANON_KEY") as String?) ?: ""
        val googleClientId: String = (project.findProperty("GOOGLE_CLIENT_ID") as String?) ?: ""
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$supabaseAnonKey\"")
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"$googleClientId\"")
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("RELEASE_KEYSTORE_PATH")
            val keystorePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
            val keyAlias = System.getenv("RELEASE_KEY_ALIAS")
            val keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                this.keyAlias = keyAlias
                this.keyPassword = keyPassword
            }
            enableV1Signing = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time on minSdk 24 needs core library desugaring.
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Compose compiler ships with Kotlin since 2.0 (org.jetbrains.kotlin.plugin.compose
    // above, same version as Kotlin) — no kotlinCompilerExtensionVersion.

    // Room schema export (rule A6): the generated schema JSON is the
    // reference the reviewer checks before tagging, not the source file.
    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }
}

dependencies {
    // Lifecycle family pinned to 2.10.0 (CI run #8 fix, round 8b).
    // Supabase 3.9.0 requires lifecycle-process 2.11.0, whose
    // dependencyConstraints upgrade the whole lifecycle family to 2.11.0 —
    // and lifecycle 2.11.0's -compose AARs declare minCompileSdk 37, which
    // fails :app:checkDebugAarMetadata against compileSdk 36. A plain
    // version (or a non-strict constraint) is treated as `require` and
    // cannot cap a higher version, so every family member is pinned with
    // strictly("2.10.0"): 2.10.0 is the newest lifecycle whose -compose
    // AARs declare minCompileSdk 35. compileSdk 37 is not an option (no
    // platforms;android-37 exists). Keep this list in sync with the
    // resolved lifecycle family (20 modules, incl. the -android twins).
    constraints {
        implementation("androidx.lifecycle:lifecycle-common") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-common-java8") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-livedata") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-livedata-core") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-livedata-core-ktx") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-process") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-runtime") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-runtime-android") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-runtime-compose") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-runtime-compose-android") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-runtime-ktx") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-runtime-ktx-android") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-service") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-viewmodel") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-viewmodel-android") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-viewmodel-compose") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-viewmodel-compose-android") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-viewmodel-ktx") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-viewmodel-savedstate") { version { strictly("2.10.0") } }
        implementation("androidx.lifecycle:lifecycle-viewmodel-savedstate-android") { version { strictly("2.10.0") } }
    }

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.media)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    // Supabase (quiz only) — BOM 3.9.0, stable. v4 alpha is NOT used.
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.auth)
    implementation(libs.supabase.realtime)

    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
