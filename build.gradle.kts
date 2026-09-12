plugins {
    `java-library`
    `maven-publish`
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
    // Fork fixing class loader issues with morphia. Because they used Thread.currentThread().getContextClassLoader() to load classes,
    // it caused issues in environments with multiple class loaders (like plugin environments).
    // This fork makes it possible to input a custom class loader, which is used in PR to load morphia classes.
    // Once this PR gets merged please switch back to the original morphia-core dependency and remove the forked one.
    // https://github.com/MorphiaOrg/morphia/pull/4159
    //api("com.github.ThomasWega.morphia:morphia-core:2.5_classloader-d0e18df745-1")
    implementation("com.github.MorphiaOrg.morphia:morphia-core:pr-4159-classloader-SNAPSHOT")
 //   api("dev.morphia.morphia:morphia-core:2.5.4-SNAPSHOT")
    implementation("org.jetbrains:annotations:26.1.0")
    implementation("org.reflections:reflections:0.10.2")
    implementation("com.google.guava:guava:33.3.1-jre")
    implementation("org.apache.commons:commons-text:1.15.0")
    implementation("com.google.code.gson:gson:2.13.2")
    api("net.kyori:adventure-text-minimessage:5.2.0")
    implementation("net.kyori:adventure-text-serializer-gson:5.2.0")
    implementation("net.kyori:adventure-text-serializer-plain:5.2.0")
    implementation("net.kyori:adventure-text-serializer-legacy:5.2.0")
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
            artifactId = rootProject.name + "-shadow"
            version = version.toString()
        }
    }
}

tasks {
    jar {
        enabled = false
    }
    shadowJar {
        archiveClassifier.set("")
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