import java.util.Properties
import java.util.zip.*
import java.io.ByteArrayOutputStream
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
}

android {
    namespace = "com.retro.launcher"
    androidResources.noCompress += "task"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.retro.launcher"
        minSdk = 34
        targetSdk = 36
        versionCode = 25
        versionName = "3.1.4"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    androidResources {
        localeFilters += "en"
    }

    signingConfigs {
        val local = rootProject.file("local.properties")
        if (local.isFile) {
            val props = Properties().apply { local.inputStream().use { load(it) } }
            props.getProperty("retro.debugKeystore")?.let { path ->
                getByName("debug").storeFile = rootProject.file(path)
            }
        }

        create("release") {
            val ks = rootProject.file("retro-release.jks")
            if (ks.exists()) {
                storeFile = ks
                storePassword = System.getenv("RETRO_KS_PASS") ?: "retrolauncher"
                keyAlias = "retro"
                keyPassword = System.getenv("RETRO_KEY_PASS") ?: "retrolauncher"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val ks = rootProject.file("retro-release.jks")
            if (ks.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = false
    }

    packaging {
        resources {
            excludes += listOf(
                "META-INF/*.kotlin_module",
                "META-INF/*.version",
                "META-INF/INDEX.LIST",
                "kotlin/**",
                "DebugProbesKt.bin"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
}

// Keep the on-device vision engine but omit its remote metrics client and transport.
val mediaPipeVersion = "0.10.35"
val coreArchive = configurations.create("coreArchive") { isTransitive = false }
val offlineCoreFile = layout.buildDirectory.file("offline/mediapipe-core.aar")
val offlineCore = tasks.register("offlineCore") {
    inputs.files(coreArchive)
    outputs.file(offlineCoreFile)
    doLast {
        val output = offlineCoreFile.get().asFile
        output.parentFile.mkdirs()
        ZipFile(coreArchive.singleFile).use { aar ->
            ZipOutputStream(output.outputStream()).use { out ->
                for (entry in aar.entries()) {
                    out.putNextEntry(ZipEntry(entry.name).apply { time = 0 })
                    aar.getInputStream(entry).use { stream ->
                        if (entry.name == "classes.jar") {
                            val buffer = ByteArrayOutputStream()
                            ZipInputStream(stream).use { jar ->
                                ZipOutputStream(buffer).use { classes ->
                                    while (true) {
                                        val item = jar.nextEntry ?: break
                                        if (item.name.substringAfterLast('/') in setOf(
                                            "TasksStatsLoggerFactory.class", "RemoteLoggingClient.class",
                                            "TasksStatsProtoLogger.class", "LoggingClient.class"
                                        )) continue
                                        classes.putNextEntry(ZipEntry(item.name).apply { time = 0 })
                                        jar.copyTo(classes)
                                        classes.closeEntry()
                                    }
                                }
                            }
                            buffer.writeTo(out)
                        } else stream.copyTo(out)
                    }
                    out.closeEntry()
                }
            }
        }
    }
}

dependencies {
    coreArchive("com.google.mediapipe:tasks-core:$mediaPipeVersion@aar")
    implementation(files(offlineCoreFile).builtBy(offlineCore))
    implementation("com.google.mediapipe:tasks-vision:$mediaPipeVersion") {
        exclude(group = "com.google.mediapipe", module = "tasks-core")
    }
    implementation("com.google.protobuf:protobuf-javalite:4.26.1")
    implementation("com.google.flogger:flogger:0.6")
    implementation("com.google.flogger:flogger-system-backend:0.6")
}
