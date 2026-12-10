plugins {
    java
    application
    id("com.gradleup.shadow") version "9.6.1"
}

group = "com.ee2be.gui"
version = "1.0.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenCentral()
    maven("https://jitpack.io")
    maven("https://repo.opencollab.dev/maven-releases/")
    maven("https://repo.opencollab.dev/maven-snapshots/")
}

val nettyVersion = "4.2.20.Final"
val webrtcJavaVersion = "1.0.1-sm.1"

dependencies {
    // Core proxy engine from EE2BE CLI package (auto-substituted with local ../cli when present)
    implementation("com.github.naoano0415:EE2BE:main-SNAPSHOT")

    // SOCKS5 proxy handler for Xbox RPC signaling WebSocket
    implementation(platform("io.netty:netty-bom:$nettyVersion"))
    implementation("io.netty:netty-handler-proxy")

    // WebRTC native library for Windows x64 (desktop app)
    runtimeOnly("io.github.sendablemetatype.webrtc:webrtc-java:$webrtcJavaVersion:windows-x86_64")

    // Modern Windows Swing Look & Feel
    implementation("com.formdev:flatlaf:3.5.4")

    // Logging backend (for GuiLogAppender)
    implementation("ch.qos.logback:logback-classic:1.5.18")
}

application {
    mainClass.set("com.ee2be.gui.GuiMain")
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(25)
    }

    shadowJar {
        archiveBaseName.set("ee2be-gui")
        archiveClassifier.set("all")
        archiveVersion.set("")
        mergeServiceFiles()
        manifest {
            attributes(
                "Main-Class" to "com.ee2be.gui.GuiMain",
                "Enable-Native-Access" to "ALL-UNNAMED"
            )
        }
    }

    build {
        dependsOn(shadowJar)
    }
}
