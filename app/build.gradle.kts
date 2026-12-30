plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "app.promise"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.promise"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        val keystorePath = System.getenv("PROMISE_KEYSTORE_PATH")
        if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("PROMISE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PROMISE_KEY_ALIAS")
                keyPassword = System.getenv("PROMISE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseSigning = signingConfigs.findByName("release")
            if (releaseSigning == null) {
                if (System.getenv("PROMISE_REQUIRE_RELEASE_KEYSTORE") == "true") {
                    throw GradleException(
                        "PROMISE_KEYSTORE_PATH must point to a valid release keystore when PROMISE_REQUIRE_RELEASE_KEYSTORE=true.",
                    )
                }
                logger.warn("Promise: PROMISE_KEYSTORE_PATH not set; release build falls back to debug keystore (not for distribution).")
            }
            signingConfig = releaseSigning ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:today"))
    implementation(project(":feature:study"))
    implementation(project(":feature:projects"))
    implementation(project(":feature:routines"))
    implementation(project(":feature:progress"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // Google Sign-In via Credential Manager
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.id)

    testImplementation(libs.junit4)
    testImplementation(libs.truth)
}

/**
 * Architectural guardrail: fails the build immediately if any Material, Material3,
 * or Google Material Views artifact enters the application dependency graph.
 */
val verifyZeroMaterial by tasks.registering {
    group = "verification"
    description = "Verifies that zero Material or Material3 dependencies exist on the runtime classpath."
    doLast {
        val bannedPrefixes = listOf(
            "androidx.compose.material:",
            "androidx.compose.material3:",
            "com.google.android.material:",
        )
        listOf("debugRuntimeClasspath", "releaseRuntimeClasspath").forEach { configName ->
            val config = configurations.getByName(configName)
            val violations = config.incoming.resolutionResult.allComponents
                .mapNotNull { it.moduleVersion }
                .map { "${it.group}:${it.name}:${it.version}" }
                .filter { coord -> bannedPrefixes.any { coord.startsWith(it) } }
            check(violations.isEmpty()) {
                "BANNED Material artifacts detected in $configName:\n${violations.joinToString("\n")}"
            }
        }
    }
}

tasks.named("check") {
    dependsOn(verifyZeroMaterial)
}
