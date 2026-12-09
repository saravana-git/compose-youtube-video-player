plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("maven-publish")
}

android {
    namespace = "com.videoplayer"
    compileSdk = 35

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

kotlin {
    explicitApi()
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    api(composeBom)
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation")
    api("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")

    val media3Version = "1.5.1"
    api("androidx.media3:media3-exoplayer:$media3Version")
    api("androidx.media3:media3-common:$media3Version")
    api("androidx.media3:media3-datasource:$media3Version")
    implementation("androidx.media3:media3-database:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")

    testImplementation("junit:junit:4.13.2")
}

afterEvaluate {
    publishing {
        publications {
            register<MavenPublication>("release") {
                groupId = project.findProperty("GROUP_ID")?.toString() ?: "com.github.saravana-git"
                artifactId = project.findProperty("ARTIFACT_ID")?.toString() ?: "compose-youtube-video-player"
                version = project.findProperty("VERSION")?.toString() ?: "1.0.0-alpha11"

                from(components["release"])

                pom {
                    name.set("Compose YouTube Video Player")
                    description.set(
                        "Jetpack Compose + Material 3 + Media3 ExoPlayer video player library mimicking YouTube's mobile media player."
                    )
                    url.set("https://github.com/saravana-git/compose-youtube-video-player")
                }
            }
        }
    }
}
