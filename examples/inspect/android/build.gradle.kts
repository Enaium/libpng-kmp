plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "cn.enaium.libpng.examples.inspect.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "cn.enaium.libpng.examples.inspect"
        minSdk = 21
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    implementation(project(":examples:inspect"))
}
