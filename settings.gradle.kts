pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenLocal()
        mavenCentral()
        // The Kotlin JS/Wasm plugin resolves its Node.js distribution here.
        ivy("https://nodejs.org/dist") {
            name = "NodeDistributions"
            patternLayout {
                artifact("v[revision]/[artifact]-v[revision]-[classifier].[ext]")
            }
            metadataSources { artifact() }
            content { includeModule("org.nodejs", "node") }
        }
        ivy("https://github.com/WebAssembly/binaryen/releases/download") {
            name = "BinaryenDistributions"
            patternLayout {
                artifact("version_[revision]/binaryen-version_[revision]-[classifier].[ext]")
            }
            metadataSources { artifact() }
            content { includeModule("com.github.webassembly", "binaryen") }
        }
    }
}

rootProject.name = "libpng-kmp"

include(":libpng-kmp")

include(":examples:decode")
include(":examples:encode")
include(":examples:inspect")
// Android application launchers for the KMP example modules. The leaf project
// names are unique because AGP 9's task graph treats duplicate leaf names
// specially when consuming app modules.
include(":examples:decode-android")
project(":examples:decode-android").projectDir = file("examples/decode/android")
include(":examples:encode-android")
project(":examples:encode-android").projectDir = file("examples/encode/android")
include(":examples:inspect-android")
project(":examples:inspect-android").projectDir = file("examples/inspect/android")

// Per-OS/arch JNI artifacts that bundle the prebuilt libpng_jni shared
// library as a classpath resource. NativeLoader extracts the matching one at
// runtime.
listOf(
    "linux-x86_64",
    "linux-aarch64",
    "darwin-x86_64",
    "darwin-aarch64",
    "windows-x86_64",
).forEach { classifier ->
    val name = ":jni-jvm-$classifier"
    include(name)
    project(name).projectDir = file("jni/jvm/$classifier")
}
