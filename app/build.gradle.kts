plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val releaseVersionCode = 67
val releaseVersionName = "1.11.11"
// Explicit opt-in: sign the debug-only Worker smoke APK with the existing release key.
val signedWorkerSmoke = System.getenv("TGWS_SIGNED_WORKER_SMOKE") == "1"
val isolatedAbiSmoke = providers.gradleProperty("isolatedAbiSmoke").orNull == "true"
val isTermuxHost = System.getenv("TERMUX_VERSION") != null ||
    System.getenv("PREFIX")?.contains("/com.termux/files/usr") == true

val buildNativeAndroid by tasks.registering(org.gradle.api.tasks.Exec::class) {
    val script = rootProject.file(
        if (isTermuxHost) "scripts/build-native-android.sh" else "scripts/build-native-android.ps1",
    )
    val nativeDir = rootProject.file("native/tgwsproxy")
    val goSources = files(
        rootProject.fileTree(nativeDir) { include("**/*.go", "go.mod", "go.sum") },
    )
    val nativeOutputs = listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64").map {
        project.file("src/main/jniLibs/$it/libtgwsproxy.so")
    }
    val isWindowsHost = System.getProperty("os.name").lowercase().contains("windows")
    val shell = when {
        isWindowsHost -> "powershell"
        isTermuxHost -> "bash"
        else -> "pwsh"
    }

    inputs.file(script)
    inputs.files(goSources)
    outputs.files(nativeOutputs)
    inputs.property("ndkRoot", System.getenv("ANDROID_NDK_ROOT") ?: "auto")
    inputs.property("termuxHost", isTermuxHost)
    workingDir = rootProject.projectDir
    if (isTermuxHost) {
        commandLine(shell, script.absolutePath)
    } else {
        commandLine(shell, "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.absolutePath)
    }
}

val generateAppIcons by tasks.registering(org.gradle.api.tasks.Exec::class) {
    val script = rootProject.file("scripts/generate-icons.py")
    val isWindows = System.getProperty("os.name").lowercase().contains("windows")
    inputs.file(script)
    inputs.file(rootProject.file("icon.png"))
    outputs.dir(project.file("src/main/res"))
    workingDir = rootProject.projectDir
    if (isWindows) {
        commandLine("py", "-3", script.absolutePath)
    } else {
        commandLine("python3", script.absolutePath)
    }
}

tasks.named("preBuild") {
    dependsOn(buildNativeAndroid, generateAppIcons)
}

android {
    namespace = "com.amurcanov.tgwsproxy"
    compileSdk = 35
    if (isTermuxHost) {
        buildToolsVersion = System.getenv("ANDROID_BUILD_TOOLS_VERSION") ?: "35.0.0"
    }

    defaultConfig {
        manifestPlaceholders["qsMatchedComponentFixture"] = "false"
        buildConfigField("boolean", "QS_MATCHED_COMPONENT_FIXTURE", "false")
        buildConfigField("boolean", "SOCKS5_ADB_FIXTURE", "false")
        applicationId = "io.github.regstar2.tgwsproxy"
        minSdk = 26
        targetSdk = 35
        versionCode = releaseVersionCode
        versionName = releaseVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        ndk {
            abiFilters.addAll(listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64"))
        }
    }

    signingConfigs {
        val keystoreFile = rootProject.file(System.getenv("KEYSTORE_FILE") ?: "tgwsproxy-release.jks")
        val keystorePassword = System.getenv("KEYSTORE_PASSWORD")
        val keyPasswordValue = System.getenv("KEY_PASSWORD")
        val keyAliasValue = System.getenv("KEY_ALIAS") ?: "tgwsproxy"

        if (keystoreFile.exists() && !keystorePassword.isNullOrBlank() && !keyPasswordValue.isNullOrBlank()) {
            create("release") {
                storeFile = keystoreFile
                storePassword = keystorePassword
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        debug {
            val qsFixture = isolatedAbiSmoke && !signedWorkerSmoke &&
                providers.gradleProperty("qsMatchedComponentFixture").orNull == "true"
            manifestPlaceholders["qsMatchedComponentFixture"] = qsFixture.toString()
            buildConfigField("boolean", "QS_MATCHED_COMPONENT_FIXTURE", qsFixture.toString())
            buildConfigField("boolean", "SOCKS5_ADB_FIXTURE", (isolatedAbiSmoke && !signedWorkerSmoke && providers.gradleProperty("socks5AdbFixture").orNull == "true").toString())
            buildConfigField("boolean", "PERSISTENT_DIAGNOSTICS_DEFAULT_ENABLED", (!signedWorkerSmoke).toString())
            if (!signedWorkerSmoke) {
                applicationIdSuffix = if (isolatedAbiSmoke) ".abismoke" else ".debug"
            }
            versionNameSuffix = "-debug"
            if (qsFixture) applicationIdSuffix = ".abismoke.auth"
            if (signedWorkerSmoke) {
                signingConfig = signingConfigs.findByName("release")
                    ?: error("Signed Worker smoke requires the existing release signing key")
            }
        }
        release {
            buildConfigField("boolean", "PERSISTENT_DIAGNOSTICS_DEFAULT_ENABLED", "false")
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }
    packaging {
        jniLibs {
            // Documented fallback for AGP below 8.5.1: extract compressed JNI
            // libraries instead of mmap'ing uncompressed entries from the APK.
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    sourceSets {
        getByName("main") {
            jniLibs.srcDir("src/main/jniLibs")
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        variant.outputs.forEach { output ->
            // Debug builds intentionally stay one code above the release code so they can be
            // installed over the most recent release during pre-release Android acceptance.
            // Same version code allows replacing the current release, then
            // installing a future release without an Android downgrade.
            output.versionCode.set(if (signedWorkerSmoke) releaseVersionCode else releaseVersionCode + 1)
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation(platform("androidx.compose:compose-bom:2024.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material")
    implementation("net.java.dev.jna:jna:5.17.0@aar")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.android.tools.build:apksig:8.5.2")
    implementation("androidx.compose.material:material-icons-extended")

    testImplementation("junit:junit:4.13.2")

    // On-device Compose tests require a separate Android test classpath.
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.02.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
