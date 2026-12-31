import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}

val android = rootProject.file("../app/src/main")
val numero = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
val version = rootProject.file("../version.txt").readText().trim().ifBlank { "1.0" }

// ---------- Code de l'appli Android, retouché pour chaque plateforme (voir outils/sources.py) ----------

fun sourcesAndroid(plateforme: String) = tasks.register<Exec>("sources${plateforme.replaceFirstChar { it.uppercase() }}") {
    val outil = rootProject.file("outils/sources.py")
    val sortie = layout.buildDirectory.dir("sources/$plateforme")
    inputs.file(outil)
    inputs.dir(android.resolve("java"))
    outputs.dir(sortie)
    commandLine("python3", outil.path, plateforme, sortie.get().asFile.path)
}
val sourcesMac = sourcesAndroid("mac")
val sourcesIos = sourcesAndroid("ios")

/** Version, clé TMDB (secret GitHub, jamais dans le dépôt) et mode d'essai. */
val buildConfig = tasks.register("buildConfig") {
    val sortie = layout.buildDirectory.dir("sources/config")
    val valeurs = mapOf(
        "TMDB_KEY" to (System.getenv("TMDB_KEY") ?: ""), "VERSION_NAME" to "$version · build $numero",
        "INTRO_TEST" to (System.getenv("LUNAR_INTRO_TEST") ?: ""),
    )
    val essai = project.hasProperty("essai")
    inputs.property("valeurs", valeurs)
    inputs.property("numero", numero)
    inputs.property("essai", essai)
    outputs.dir(sortie)
    doLast {
        sortie.get().file("BuildConfig.kt").asFile.writeText(
            "package com.razhalpox.iptvtablette\n\nobject BuildConfig {\n" +
                valeurs.entries.joinToString("") { (k, v) -> "    const val $k = \"${v.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")}\"\n" } +
                "    const val VERSION_CODE = $numero\n    const val ESSAI = $essai\n}\n",
        )
    }
}

kotlin {
    jvm()
    val ios = listOf(iosArm64(), iosSimulatorArm64())
    ios.forEach {
        it.binaries.framework {
            baseName = "LunarCommun"
            isStatic = true
            binaryOption("bundleId", "com.razhalpox.lunartv.commun")
        }
    }

    compilerOptions {
        optIn.addAll("kotlin.time.ExperimentalTime", "kotlin.concurrent.atomics.ExperimentalAtomicApi")
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        // Même code pour l'ordinateur et pour iOS, compilé une fois avec les briques de chacun (Java d'un côté, les nôtres de l'autre)
        val partage = file("src/partage/kotlin")
        commonMain.dependencies {
            val compose = "1.12.2"
            implementation("org.jetbrains.compose.runtime:runtime:$compose")
            implementation("org.jetbrains.compose.ui:ui:$compose")
            implementation("org.jetbrains.compose.ui:ui-backhandler:$compose")
            implementation("org.jetbrains.compose.foundation:foundation:$compose")
            implementation("org.jetbrains.compose.animation:animation:$compose")
            implementation("org.jetbrains.compose.material:material-ripple:$compose")
            implementation("org.jetbrains.compose.material3:material3:1.12.0-alpha03")
            implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel:2.11.0")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            implementation("io.coil-kt.coil3:coil-compose:3.6.3")
            implementation("com.squareup.okio:okio:3.16.4")
        }
        jvmMain {
            kotlin.srcDirs(partage, sourcesMac, buildConfig)
            // Images et polices de l'appli Android
            resources.srcDirs(android.resolve("res/font"), android.resolve("res/drawable-nodpi"), android.resolve("res/drawable-xxxhdpi"), android.resolve("res/drawable"))
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
                implementation("com.squareup.okhttp3:okhttp:4.12.0")
                implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
                implementation("net.java.dev.jna:jna:5.17.0")
            }
        }
        iosMain {
            kotlin.srcDirs(partage, sourcesIos, buildConfig)
            dependencies {
                implementation("io.coil-kt.coil3:coil-network-core:3.6.3")
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.razhalpox.iptvtablette.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi)
            packageName = "Lunar TV"
            packageVersion = "$version.$numero".split('.').let { p -> (p + "0").take(3).joinToString(".") }
            description = "Lecteur IPTV personnel"
            vendor = "Lunar TV"
            // VLC, préparé par outils/vlc.sh
            appResourcesRootDir.set(layout.buildDirectory.dir("vlc"))
            // jdk.localedata : les noms des jours et des mois en français
            modules("java.instrument", "java.naming", "java.management", "jdk.unsupported", "jdk.crypto.ec", "jdk.localedata")
            macOS {
                bundleID = "com.razhalpox.lunartv"
                dockName = "Lunar TV"
                iconFile.set(rootProject.file("icones/LunarTV.icns"))
                minimumSystemVersion = "13.0"
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSAppTransportSecurity</key><dict><key>NSAllowsArbitraryLoads</key><true/></dict>
                        <key>LSAppNapIsDisabled</key><true/>
                        <key>NSLocalNetworkUsageDescription</key><string>Pour recevoir ou envoyer tes réglages à un autre appareil de la maison, et lire les flux de ton réseau.</string>
                    """.trimIndent()
                }
            }
        }
        buildTypes.release.proguard { isEnabled.set(false) }
    }
}
