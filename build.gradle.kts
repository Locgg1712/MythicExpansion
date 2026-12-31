plugins {
    java
    jacoco
}

group = "dev.mythicexpansion"
version = "3.3.1-mc.26.x"

val paperApiVersion = providers.gradleProperty("paperApiVersion").orElse("26.3.build.277-stable").get()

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
    mavenCentral()
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    compileOnly("io.lumine:Mythic-Dist:5.14.0")
    compileOnly("com.sk89q.worldedit:worldedit-bukkit:7.4.6")
    compileOnly("me.clip:placeholderapi:2.11.6")

    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation("io.lumine:Mythic-Dist:5.14.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.mockito:mockito-core:5.20.0")
    testImplementation("org.mockito:mockito-junit-jupiter:5.20.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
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
    testLogging {
        events("passed", "skipped", "failed")
    }
}

fun resolveGitOutput(vararg args: String): String = try {
    val proc = ProcessBuilder(args.toList())
        .directory(rootDir)
        .redirectErrorStream(true)
        .start()
    val text = proc.inputStream.bufferedReader().readText().trim()
    if (proc.waitFor() == 0 && text.isNotBlank()) text else "unknown"
} catch (_: Exception) {
    "unknown"
}

val gitHeadCommit = resolveGitOutput("git", "rev-parse", "--short=12", "HEAD")
val buildGitCommit = (gitHeadCommit.takeUnless { it == "unknown" }
    ?: System.getenv("GITHUB_SHA")?.takeIf { it.isNotBlank() }
    ?: "unknown").take(12)
val buildGitRef = System.getenv("RELEASE_BUILD_REF")?.takeIf { it.isNotBlank() }
    ?: System.getenv("GITHUB_REF_NAME")?.takeIf { it.isNotBlank() }
    ?: resolveGitOutput("git", "rev-parse", "--abbrev-ref", "HEAD")

tasks.jar {
    archiveBaseName.set("MythicExpansion")
    archiveVersion.set(project.version.toString())
    manifest {
        attributes(
            "Implementation-Title" to "MythicExpansion",
            "Implementation-Version" to project.version.toString(),
            "Git-Commit" to buildGitCommit,
            "Git-Ref" to buildGitRef,
            "Paper-Api-Version" to paperApiVersion,
            "Build-Java-Version" to "25"
        )
    }
}

// The JVM tests read these files directly. Gradle must invalidate cached results on pack/YAML edits.
val gameplayFiles = files("examples", "packs/amethyst-spear/MythicMobs",
    "packs/amethyst-spear/MythicExpansion", "src/main/resources")
tasks.withType<Test>().configureEach {
    inputs.files(gameplayFiles).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(fileTree("packs") {
        include("**/*.yml", "**/*.yaml", "**/*.json", "**/*.mcmeta", "**/*.bbmodel", "**/*.ogg", "**/*.png", "**/*.md", "**/*.zip")
        exclude("**/renders/**", "**/renders_v2/**", "**/__pycache__/**")
    }).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(fileTree("src/main/java") { include("**/*.java") })
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

tasks.register<Test>("quickCheck") {
    group = "verification"
    description = "Fast gameplay and pack contracts for the edit loop."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("contract") }
    failFast = true
    extensions.configure<JacocoTaskExtension> { isEnabled = false }
}

jacoco { toolVersion = "0.8.15" }
tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports { xml.required.set(true) }
}

// PIT runs in a separate JVM. Tooling dependencies never enter the server JAR.
val pit by configurations.creating
dependencies {
    pit("org.pitest:pitest-command-line:1.31.1")
    pit("org.pitest:pitest-junit5-plugin:1.2.3")
}
tasks.register<JavaExec>("mutationTest") {
    group = "verification"
    description = "Check whether gameplay tests detect deliberate changes to core logic."
    dependsOn(tasks.test)
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) })
    classpath = pit + sourceSets.test.get().runtimeClasspath
    mainClass.set("org.pitest.mutationtest.commandline.MutationCoverageReport")
    args("--reportDir", layout.buildDirectory.dir("reports/pit").get().asFile.absolutePath,
        "--sourceDirs", file("src/main/java").absolutePath,
        "--targetClasses", listOf("weapon.WeaponCooldownManager", "weapon.WeaponSkillBinding",
            "drop.DropAmountEngine", "projectile.BouncePhysics").joinToString(",") { "dev.mythicexpansion.modules.$it" },
        "--targetTests", "dev.mythicexpansion.contract.*,dev.mythicexpansion.weapon.*,dev.mythicexpansion.drop.*,dev.mythicexpansion.projectile.*",
        "--mutationThreshold", "90", "--coverageThreshold", "95",
        "--threads", "2", "--outputFormats", "HTML,XML", "--timestampedReports", "false")
}
