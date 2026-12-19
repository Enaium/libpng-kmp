@file:Suppress("DEPRECATION")
@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    android {
        namespace = "cn.enaium.libpng.examples.decode"
        compileSdk = 37
        minSdk = 21

        compilations.configureEach {
            compileTaskProvider.configure {
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_21)
                }
            }
        }
    }

    js {
        nodejs()
        binaries.executable()
    }
    wasmJs {
        nodejs()
        binaries.executable()
    }

    val desktopTargets = listOf(macosArm64(), macosX64(), linuxX64(), linuxArm64(), mingwX64())
    val appleMobileTargets = listOf(
        iosArm64(), iosX64(), iosSimulatorArm64(),
        tvosArm64(), tvosSimulatorArm64(),
        watchosArm64(), watchosSimulatorArm64(), watchosDeviceArm64(),
    )
    // Android native targets are declared so the shared example compiles for
    // every Kotlin/Native ABI the bindings support; Android devices run the
    // JVM variant packaged by the sibling android app module.
    androidNativeArm64()
    androidNativeArm32()
    androidNativeX64()
    androidNativeX86()

    (desktopTargets + appleMobileTargets).forEach { target ->
        target.binaries.executable {
            entryPoint = "cn.enaium.libpng.examples.decode.main"
        }
    }

    sourceSets {
        val commonMain = getByName("commonMain")
        val nativeMain = maybeCreate("nativeMain").apply { dependsOn(commonMain) }
        listOf(
            "macosArm64Main", "macosX64Main", "linuxX64Main", "linuxArm64Main", "mingwX64Main",
            "iosArm64Main", "iosX64Main", "iosSimulatorArm64Main",
            "tvosArm64Main", "tvosSimulatorArm64Main",
            "watchosArm64Main", "watchosSimulatorArm64Main", "watchosDeviceArm64Main",
            "androidNativeArm64Main", "androidNativeArm32Main", "androidNativeX64Main", "androidNativeX86Main",
        ).forEach { getByName(it).dependsOn(nativeMain) }
        getByName("jsMain").dependsOn(commonMain)
        getByName("wasmJsMain").dependsOn(commonMain)

        jvm {
            mainRun {
                mainClass = "cn.enaium.libpng.examples.decode.Main_jvmKt"
            }
        }

        commonMain {
            dependencies {
                implementation(project(":libpng-kmp"))
            }
        }
    }
}
