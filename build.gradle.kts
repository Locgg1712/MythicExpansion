plugins {
    java
}

group = "dev.mythicexpansion"
version = "3.0.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    maven("https://maven-central.storage-download.googleapis.com/maven2/") {
        name = "google-maven-central"
    }
    maven("https://repo.papermc.io/repository/maven-public/") {
        name = "papermc"
    }
    maven("https://mvn.lumine.io/repository/maven-public/") {
        name = "lumine"
    }
    maven("https://maven.enginehub.org/repo/") {
        name = "enginehub"
    }
    maven("https://repo.helpch.at/releases/") {
        name = "helpchat"
    }
    flatDir {
        dirs("libs")
    }
    mavenCentral()
}

val localLibs by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.277-stable")
    compileOnly("io.lumine:Mythic-Dist:5.14.0")
    compileOnly("com.sk89q.worldedit:worldedit-bukkit:7.4.6")
    compileOnly("me.clip:placeholderapi:2.11.6")
    localLibs(fileTree("libs") {
        include("**/*.jar")
        exclude("MythicExpansion-*.jar")
    })

    testImplementation("io.papermc.paper:paper-api:26.3.build.277-stable")
    testImplementation("io.lumine:Mythic-Dist:5.14.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.mockito:mockito-core:5.15.2")
    testImplementation("org.mockito:mockito-junit-jupiter:5.15.2")
}

val orderedLocalLibs = files(provider { localLibs.files.sortedBy { it.name.lowercase() } })

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
    classpath = classpath + orderedLocalLibs
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString()
    )
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.test {
    useJUnitPlatform()
    classpath = classpath + orderedLocalLibs
    testLogging {
        events("passed", "skipped", "failed")
    }
}

tasks.jar {
    archiveBaseName.set("MythicExpansion")
    archiveVersion.set(project.version.toString())
}
