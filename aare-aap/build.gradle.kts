// Isolated JVM build of AARE's phone-side AAP protocol engine.
// The upstream repository is pinned as a submodule; no AARE APK or app UI is bundled.
plugins {
    // Reuse the Kotlin Gradle plugin already loaded by the root Android build.
    id("org.jetbrains.kotlin.jvm")
    id("com.google.protobuf") version "0.9.4"
    `java-library`
}

kotlin {
    jvmToolchain(17)
    sourceSets {
        main {
            kotlin.srcDir("../third_party/AARE/aap/src/main/kotlin")
        }
    }
}

sourceSets {
    main {
        proto {
            srcDir("../third_party/AARE/aap/src/main/proto")
        }
    }
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:4.36.2"
    }
    generateProtoTasks {
        all().configureEach {
            builtins {
                named("java") {
                    option("lite")
                }
            }
        }
    }
}

dependencies {
    api("com.google.protobuf:protobuf-javalite:4.36.2")
}

// Ensure Kotlin JVM outputs are packaged in the Java library artifact consumed by :app.
tasks.named<Jar>("jar") {
    from(layout.buildDirectory.dir("classes/kotlin/main"))
}
