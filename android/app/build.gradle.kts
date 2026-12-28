import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// La firma sta in keystore.properties, fuori dal repo (che è pubblico)
val keys = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// index.html della root finisce dentro l'app, così funziona offline
val webAssets = layout.buildDirectory.dir("webassets")
val copyWeb by tasks.registering(Copy::class) {
    from(rootProject.file("../index.html"))
    into(webAssets)
}

android {
    namespace = "app.groovy.editor"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.groovy.editor"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    signingConfigs {
        if (!keys.isEmpty) create("release") {
            storeFile = rootProject.file(keys.getProperty("storeFile"))
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("keyPassword")
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    sourceSets["main"].assets.srcDir(webAssets)
    dependenciesInfo { includeInApk = false }
}

tasks.named("preBuild") { dependsOn(copyWeb) }
