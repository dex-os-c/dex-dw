plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    androidResources { noCompress += "task" }
    namespace = "com.dex.dw"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dex.dw"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.mediapipe.genai)
    implementation(libs.vosk) { exclude(group = "net.java.dev.jna") }
    implementation("net.java.dev.jna:jna:5.13.0@aar")
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Fetch the offline speech model (about 40 MB) once, at build time.
val voskModel by tasks.registering {
    val assets = file("src/main/assets")
    val target = File(assets, "model-en-us")
    val zip = layout.buildDirectory.file("vosk.zip")
    outputs.dir(target)
    doLast {
        val out = zip.get().asFile.apply { parentFile.mkdirs() }
        uri("https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip").toURL()
            .openStream().use { input -> out.outputStream().use { input.copyTo(it) } }
        copy {
            from(zipTree(out))
            into(target)
            eachFile { path = path.substringAfter('/') }
            includeEmptyDirs = false
        }
        File(target, "uuid").writeText("vosk-small-en-us-0.15")
    }
}
tasks.named("preBuild") { dependsOn(voskModel) }

// Bundle the offline chat model (Qwen2.5 0.5B, Apache 2.0, about 520 MB) at build time.
val chatModel by tasks.registering {
    val target = file("src/main/assets/llm/model.task")
    outputs.file(target)
    doLast {
        val repo = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct"
        val api = repo.replace("huggingface.co/", "huggingface.co/api/models/")
        val info = groovy.json.JsonSlurper().parseText(uri(api).toURL().readText()) as Map<*, *>
        val names = (info["siblings"] as List<*>).map { (it as Map<*, *>)["rfilename"].toString() }
            .filter { it.endsWith(".task") }
        val name = names.firstOrNull { "q8" in it && "1280" in it } ?: names.first()
        target.parentFile.mkdirs()
        uri("$repo/resolve/main/$name").toURL().openStream().use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
    }
}
tasks.named("preBuild") { dependsOn(chatModel) }
