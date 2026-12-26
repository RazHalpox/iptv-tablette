plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
// Version d'essai pour les captures d'écran automatiques (workflow captures.yml) : jamais publiée
val captures = project.hasProperty("captures")

android {
    namespace = "com.razhalpox.iptvtablette"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.razhalpox.iptvtablette"
        minSdk = 26
        targetSdk = 36
        // Essais : toujours plus ancienne que la version publiée, pour que la mise à jour soit proposée
        versionCode = if (captures) 1 else runNumber
        // Clé TMDB intégrée : fournie à la compilation par le secret GitHub TMDB_KEY (jamais dans le dépôt)
        buildConfigField("String", "TMDB_KEY", "\"${System.getenv("TMDB_KEY") ?: ""}\"")
        // Version d'essai : minutages de génériques fournis par le faux fournisseur (vide dans la version publiée)
        buildConfigField("String", "INTRO_TEST", if (captures) "\"http://10.0.2.2:8080\"" else "\"\"")
        // Version d'essai : le lancement est chronométré dans le journal d'Android
        buildConfigField("boolean", "ESSAI", "$captures")
        // Version affichée : celle de version.txt (ex. « 1.0 »), plus le numéro de compilation
        val base = rootProject.file("version.txt").takeIf { it.exists() }?.readText()?.trim()?.ifBlank { null } ?: "1.0"
        versionName = "$base · build $runNumber"
        ndk {
            // ARM 64 bits (MagicPad 4) et 32 bits (boîtiers TV comme le Formuler Z12)
            abiFilters += if (captures) listOf("x86_64", "x86") else listOf("arm64-v8a", "armeabi-v7a")   // 32 bits pour les boîtiers TV
        }
    }

    signingConfigs {
        create("perso") {
            storeFile = file("release.jks")
            // La clé et son mot de passe sont dans les secrets GitHub (jamais dans le dépôt)
            storePassword = System.getenv("NEXORA_KEYSTORE_PASSWORD") ?: ""
            keyAlias = "iptv"
            keyPassword = System.getenv("NEXORA_KEYSTORE_PASSWORD") ?: ""
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (captures) "debug" else "perso")
        }
        debug {
            if (!captures) signingConfig = signingConfigs.getByName("perso")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
        textReport = true
        textOutput = file("build/reports/lint.txt")
        disable += setOf("UnsafeOptInUsageError", "MissingTranslation", "IconLauncherShape", "GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // Bibliothèques compressées dans l'APK : téléchargement bien plus léger
        jniLibs.useLegacyPackaging = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")

    val media3 = "1.9.0"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-common:$media3")
    implementation("androidx.media3:media3-datasource:$media3")
    implementation("androidx.media3:media3-extractor:$media3")
    // Décodeur audio logiciel (AC3, E-AC3, DTS...) pour les chaînes dont le son n'est pas lu par la tablette
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1")

    // Second moteur de lecture : VLC (désentrelacement du 1080i, flux difficiles)
    implementation("org.videolan.android:libvlc-all:3.7.6")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Installe les profils de compilation (Compose + Nexora) même hors Play Store : appli fluide dès les premiers lancements
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
}
