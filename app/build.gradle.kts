import org.gradle.api.GradleException
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.compile.JavaCompile
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val versionProperties = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val appVersionCode = versionProperties.getProperty("VERSION_CODE").toInt()
val appVersionName = listOf("VERSION_MAJOR", "VERSION_MINOR", "VERSION_PATCH")
    .joinToString(".") { versionProperties.getProperty(it) }

val releaseKeystorePath = providers.environmentVariable("KEYSTORE_PATH").orNull
val releaseStorePassword = providers.environmentVariable("STORE_PASSWORD").orNull
val releaseKeyPassword = providers.environmentVariable("KEY_PASSWORD").orNull
val hasReleaseSigning = listOf(releaseKeystorePath, releaseStorePassword, releaseKeyPassword)
    .all { !it.isNullOrBlank() }

val nativeOutput = layout.buildDirectory.dir("generated/jniLibs")
val btleplugJavaOutput = layout.buildDirectory.dir("generated/btleplug-java")
val cargoHome = providers.environmentVariable("CARGO_HOME")
    .map { file(it) }
    .orElse(providers.systemProperty("user.home").map { file("$it/.cargo") })

val buildNative by tasks.registering(Exec::class) {
    group = "build"
    description = "Builds the embedded Buttplug server for Android ABIs."
    workingDir = rootProject.file("native")
    commandLine(
        "cargo", "ndk",
        "-t", "arm64-v8a",
        "-t", "armeabi-v7a",
        "-t", "x86_64",
        "-P", "24",
        "-o", nativeOutput.get().asFile.absolutePath,
        "build", "--release",
    )
    inputs.files(fileTree(rootProject.file("native")) {
        exclude("target/**")
    })
    outputs.dir(nativeOutput)
}

val prepareBtleplugJava by tasks.registering {
    group = "build"
    description = "Adds btleplug's JNI-only Java support classes to the Android source set."
    dependsOn(buildNative)
    outputs.dir(btleplugJavaOutput)
    doLast {
        val registrySources = cargoHome.get().resolve("registry/src")
        val crateManifests = fileTree(registrySources) {
            include("**/btleplug-0.13.5/Cargo.toml")
        }.files
        val javaSource = crateManifests.firstOrNull()
            ?.parentFile
            ?.resolve("src/droidplug/java/src/main/java")
            ?: throw GradleException("btleplug 0.13.5 was not found in Cargo's source cache.")
        if (!javaSource.isDirectory) {
            throw GradleException("btleplug Android JNI sources are missing at $javaSource")
        }
        project.copy {
            from(javaSource)
            into(btleplugJavaOutput)
        }

        val peripheralFile = btleplugJavaOutput.get().asFile
            .resolve("com/nonpolynomial/btleplug/android/impl/Peripheral.java")
        val peripheralSource = peripheralFile.readText()
        val callbackPattern = Regex(
            "(?m)^([ \\t]*)@Override\\r?\\n[ \\t]*public void onConnectionStateChange\\(" +
                "BluetoothGatt gatt, int status, int newState\\) \\{",
        )
        val callback = callbackPattern.findAll(peripheralSource).lastOrNull()
        if (callback == null) {
            throw GradleException("Could not find btleplug's disconnect callback to annotate its permission use.")
        }
        val lineEnding = if (callback.value.contains("\r\n")) "\r\n" else "\n"
        peripheralFile.writeText(
            peripheralSource.replaceRange(
                callback.range,
                "${callback.groupValues[1]}@SuppressLint(\"MissingPermission\")$lineEnding${callback.value}",
            ),
        )
    }
}

android {
    namespace = "app.buzzy"
    compileSdk = 37
    compileSdkMinor = 2
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "app.buzzy"
        minSdk = 24
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    sourceSets["main"].java.srcDir(btleplugJavaOutput.get().asFile)
    sourceSets["main"].jniLibs.srcDir(nativeOutput.get().asFile)

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseStorePassword
                keyAlias = "upload"
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(prepareBtleplugJava)
}

tasks.withType<JavaCompile>().configureEach {
    dependsOn(prepareBtleplugJava)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.datastore:datastore-preferences:1.2.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}