plugins {
    `java-library`
    `maven-publish`
    id("com.planetrealms.java-conventions") // FIXME add version back
    id("io.freefair.lombok") version "9.5.0"
    id("com.gradleup.shadow") version "9.6.0"
}

repositories {
    mavenLocal()
    mavenCentral()
    maven("https://jitpack.io")
}

val javaVersion = 25

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion))
}

dependencies {
    implementation("dev.morphia.morphia:morphia-core:2.5.3")
    implementation("org.jetbrains:annotations:26.1.0")
    implementation("org.reflections:reflections:0.10.2")
    implementation("com.google.guava:guava:33.3.1-jre")
    implementation("org.apache.commons:commons-text:1.15.0")
    implementation("com.google.code.gson:gson:2.13.2")
    api("net.kyori:adventure-text-minimessage:4.26.1")
    implementation("net.kyori:adventure-text-serializer-gson:4.26.1")
    implementation("net.kyori:adventure-text-serializer-plain:4.26.1")
    implementation("net.kyori:adventure-text-serializer-legacy:4.26.1")
}

group = "com.planetrealms"
version = "0.1-SNAPSHOT"
description = "commons"

publishing {
    publications {
        create<MavenPublication>("shadow") {
            from(components["shadow"])
            groupId = group.toString()
            // Doing this to fix my local issue where IDE doesn't resolve it correctly in other projects
            artifactId = rootProject.name + "-all"
            version = version.toString()
        }
    }
}

tasks {
    jar {
        enabled = false
    }
    shadowJar {
        archiveClassifier.set("all")
        relocate("dev.morphia", "com.planetrealms.morphia")
        relocate("org.reflections", "com.planetrealms.reflections")
        relocate("org.apache.commons.text", "com.planetrealms.text")
    }

    build {
        dependsOn(shadowJar)
    }

    compileJava {
        options.encoding = Charsets.UTF_8.name()

        options.release.set(javaVersion)
    }
    javadoc {
        options.encoding = Charsets.UTF_8.name()
    }
}
