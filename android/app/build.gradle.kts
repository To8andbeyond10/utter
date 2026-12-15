plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val inspection = layout.buildDirectory.dir("inspection")
val prepareInspection by tasks.registering(Exec::class) {
    val script = rootProject.file("media_assets.py")
    inputs.file(script)
    outputs.dir(inspection)
    commandLine("python3", script.absolutePath)
}
tasks.named("preBuild") { dependsOn(prepareInspection) }

android {
    namespace = "com.clarifi.mobile"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.clarifi.mobile"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Shared, public debug key (standard android/android credentials) so every CI debug APK
    // installs over the previous one. Not a release key; Play builds must use a private one.
    signingConfigs.getByName("debug") {
        storeFile = file("debug.keystore")
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // The existing mascot is reused when Android lives next to brand/ in the repository.
    sourceSets.getByName("main").assets.srcDirs("../../brand")
    sourceSets.getByName("main").assets.srcDir(inspection.map { it.dir("assets") })
    androidResources { noCompress += "onnx" }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation(files(inspection.map { it.file("c2pa.aar") }).builtBy(prepareInspection))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.23.2")
    testImplementation("org.json:json:20250517")
    val composeBom = platform("androidx.compose:compose-bom:2025.10.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}

// Host-only runtime, never included in the Android package.
val probeRuntime by configurations.creating
dependencies { add(probeRuntime.name, "com.microsoft.onnxruntime:onnxruntime:1.23.2") }
val probeModel by tasks.registering(Exec::class) {
    dependsOn(prepareInspection)
    val program = rootProject.file("ModelProbe.java")
    val graph = inspection.get().file("assets/detectra.onnx").asFile
    inputs.files(program, graph, probeRuntime)
    doFirst {
        (this as Exec).commandLine("java", "-cp", probeRuntime.asPath, program.absolutePath, graph.absolutePath)
    }
}
tasks.withType<Test>().configureEach {
    dependsOn(probeModel)
    testLogging { events("passed", "failed", "skipped") }
}
