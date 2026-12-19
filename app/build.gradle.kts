plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.mora.widget"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.mora.widget"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.1.1"

    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
}