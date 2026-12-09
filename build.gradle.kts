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
val networkmVersion = "2.0.0"
val webrtcJavaVersion = "1.0.1-sm.1"
val protocolVersion = "e8485f50"

dependencies {
    // Netty 4.2 + SOCKS5 proxy handler for Xbox RPC signaling WebSocket
    implementation(platform("io.netty:netty-bom:$nettyVersion"))
    implementation("io.netty:netty-handler")
    implementation("io.netty:netty-handler-proxy")
    implementation("io.netty:netty-codec-http")

    // EduGeyser NetworkM: NetherNet (WebRTC) + RakNet transports
    implementation("io.github.sendablemetatype.netty:netty-transport-common:$networkmVersion")
    implementation("io.github.sendablemetatype.netty:netty-transport-nethernet:$networkmVersion")
    implementation("io.github.sendablemetatype.netty:netty-transport-raknet:$networkmVersion")

    // WebRTC native library for Windows x64 (desktop app)
    runtimeOnly("io.github.sendablemetatype.webrtc:webrtc-java:$webrtcJavaVersion:windows-x86_64")

    // EduGeyser education-edition-support (CloudburstMC Protocol fork with Education Edition codecs)
    implementation("com.github.EduGeyser.education-edition-support:common:$protocolVersion")
    implementation("com.github.EduGeyser.education-edition-support:bedrock-codec:$protocolVersion")
    implementation("com.github.EduGeyser.education-edition-support:bedrock-connection:$protocolVersion")

    // Xbox Live / Microsoft Account authentication (with built-in SOCKS5 ProxyHandler)
    implementation("net.raphimc:MinecraftAuth:5.0.2")

    // Modern Windows 11-grade Swing Look & Feel
    implementation("com.formdev:flatlaf:3.5.4")

    // JSON configuration
    implementation("com.google.code.gson:gson:2.13.1")

    // Logging (SLF4J 2.0 + Logback)
    implementation("org.slf4j:slf4j-api:2.0.17")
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
