plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

group = "com.kiokouwhite"
version = "0.1.0-SNAPSHOT"
description = "Crossfight UHC - un UHC à personnages pour Paper 26.3"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.273-stable")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks {
    compileJava {
        options.encoding = "UTF-8"
        options.release.set(25)
        options.compilerArgs.add("-Xlint:deprecation")
    }
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }
    shadowJar {
        archiveClassifier.set("")
        archiveBaseName.set("CrossfightUHC")
        // Le plugin n'utilise que des noms officiels (Mojang) : Paper n'a pas a le retraduire au demarrage.
        manifest { attributes["paperweight-mappings-namespace"] = "mojang" }
    }
    build { dependsOn(shadowJar) }
    test { useJUnitPlatform() }
}
