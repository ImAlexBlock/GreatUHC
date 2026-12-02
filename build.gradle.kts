plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

group = "io.github.greatericontop"
version = "1.3.0"
description = "UHC minigame plugin"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly("me.clip:placeholderapi:2.11.6")

    // Runtime libraries, downloaded by Paper at startup (see plugin.yml `libraries`).
    compileOnly("com.zaxxer:HikariCP:6.3.3")
    compileOnly("org.xerial:sqlite-jdbc:3.54.1.0")
    compileOnly("com.mysql:mysql-connector-j:9.7.0")
    compileOnly("org.postgresql:postgresql:42.7.15")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }

    processResources {
        filesMatching("plugin.yml") {
            expand("version" to project.version)
        }
    }

    runServer {
        minecraftVersion("1.21.11")
        downloadPlugins {
            // PlaceholderAPI is a hard dependency, so the run server needs it too.
            url("https://repo.extendedclip.com/releases/me/clip/placeholderapi/2.11.6/placeholderapi-2.11.6.jar")
        }
        // run-task does not accept the Minecraft EULA for us
        doFirst {
            val runDir = layout.projectDirectory.dir("run").asFile
            runDir.mkdirs()
            File(runDir, "eula.txt").writeText("eula=true\n")
        }
    }
}
