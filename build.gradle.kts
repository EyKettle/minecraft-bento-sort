plugins {
    id("net.fabricmc.fabric-loom") version "1.19.7"
    id("com.modrinth.minotaur") version "2.10.0"
    `java-library`
}

group = "io.github.eykettle"

val modVersion = providers.gradleProperty("mod_version").orNull
    ?: throw GradleException("mod_version is required; set it in gradle.properties")
val minecraftVersion = providers.gradleProperty("minecraft_version").orNull
    ?: throw GradleException("minecraft_version is required")

version = "${modVersion}+${minecraftVersion}"

base {
    archivesName = "bento-sort"
}

repositories {
    mavenCentral()
    maven {
        name = "Shedaniel"
        url = uri("https://maven.shedaniel.me/")
    }
    maven {
        name = "TerraformersMC"
        url = uri("https://maven.terraformersmc.com/releases/")
    }
}

loom {
    splitEnvironmentSourceSets()

    accessWidenerPath.set(file("src/main/resources/bento-sort.accesswidener"))

    mods {
        register("bento-sort") {
            sourceSet(sourceSets.main.get())
            sourceSet(sourceSets.getByName("client"))
        }
    }
}

fabricApi {
    configureTests {
        createSourceSet.set(true)
        modId.set("bento-sort-tests")
        enableGameTests.set(true)
        enableClientGameTests.set(false)
        eula.set(true)
        clearRunDirectory.set(false)
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${project.property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${project.property("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${project.property("fabric_api_version")}")
    // Cloth Config backs the settings screen. The mod sorts without it, so it is
    // compiled against and never shipped: nothing loads ConfigScreen until a check
    // has found it installed.
    compileOnly("me.shedaniel.cloth:cloth-config-fabric:${project.property("cloth_config_version")}")
    // ModMenu is a launcher-side mod list. The mod works without it, so it is
    // compiled against and never shipped: an entrypoint only ModMenu asks for.
    compileOnly("com.terraformersmc:modmenu:${project.property("modmenu_version")}")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("me.shedaniel.cloth:cloth-config-fabric:${project.property("cloth_config_version")}")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 25
}

tasks.processResources {
    val resourceVersion = project.version.toString()
    inputs.property("version", resourceVersion)
    filesMatching("fabric.mod.json") {
        expand("version" to resourceVersion)
    }
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

/**
 * The section of CHANGELOG.md for one release, for a release note to quote.
 *
 * <p>The heading is looked for as a whole line rather than with substringAfter, so a
 * missing heading fails instead of quietly returning the file. The date after the
 * version is allowed but not required, because a date alone must not pass the
 * check that follows: an empty section is a release note that says nothing.
 */
fun changelogFor(releaseVersion: String): String {
    val lines = rootProject.file("CHANGELOG.md").readLines()
    val heading = "## [$releaseVersion]"
    val start = lines.indexOfFirst { it == heading || it.startsWith("$heading ") }
    check(start >= 0) { "CHANGELOG.md is missing heading: $heading" }
    val section = lines.drop(start + 1)
        .takeWhile { !it.startsWith("## [") }
        .joinToString("\n")
        .trim()
    check(section.isNotBlank()) { "CHANGELOG.md section is empty: $heading" }
    return section
}

/**
 * Refuses a tag that disagrees with the project's own version.
 *
 * <p>The tag is checked against mod_version rather than overriding it. A tag that
 * wins over the project would build an artifact labelled with a version no commit
 * ever held, and the mismatch that caused it would never be seen.
 */
tasks.register("verifyReleaseVersion") {
    group = "verification"
    description = "Checks that the release tag matches mod_version and has a changelog."

    val modVersionValue = modVersion
    val tagVersion = providers.gradleProperty("releaseModVersion")

    doLast {
        val tagged = tagVersion.orNull
            ?: error("Pass -PreleaseModVersion=<version from the v<version> tag>")
        check(tagged == modVersionValue) {
            "Tag version $tagged does not match mod_version=$modVersionValue"
        }
        changelogFor(tagged)
    }
}

/** Writes the release note for one version, for a workflow to read. */
tasks.register("releaseNotes") {
    group = "publishing"
    description = "Writes the changelog section for a version to build/release-notes.md."

    val tagVersion = providers.gradleProperty("releaseModVersion")

    doLast {
        val tagged = tagVersion.orNull
            ?: error("Pass -PreleaseModVersion=<version from the v<version> tag>")
        val note = layout.buildDirectory.file("release-notes.md").get().asFile
        note.parentFile.mkdirs()
        note.writeText(changelogFor(tagged) + "\n")
    }
}

/**
 * The stability level Modrinth shows for this version. A release candidate is beta:
 * Modrinth has no level for it, and calling it a release would hide that it is not final.
 */
fun modrinthVersionType(released: String): String = when {
    released.contains("-alpha") -> "alpha"
    released.contains("-beta") || released.contains("-rc") -> "beta"
    else -> "release"
}

// The token comes from MODRINTH_TOKEN, which Minotaur reads by convention; naming it
// here would write it into anything that echoes the build script.
modrinth {
    projectId.set("iJTD58tC")

    // Not the project version: Minecraft 26.3 is a field of its own on Modrinth, so
    // repeating it in the number would read as part of the mod's version.
    versionNumber.set(modVersion)

    // No remapJar exists here to copy the README's advice from. 26.3 ships
    // unobfuscated, so Loom registers none and this jar is already the mod.
    uploadFile.set(tasks.jar)

    gameVersions.set(listOf(minecraftVersion))
    loaders.set(listOf("fabric"))

    environment.set("client_only_server_optional")
    versionType.set(modrinthVersionType(modVersion))

    changelog.set(providers.provider { changelogFor(modVersion) })

    // Neither settings screen needs to exist for the mod to sort, so a player
    // without them is missing a screen, not a mod.
    required.project("fabric-api")
    optional.project("cloth-config")
    optional.project("modmenu")

    // Prints the payload instead of uploading it, for checking the metadata
    // without spending a version number.
    debugMode.set(providers.gradleProperty("modrinthDebug").isPresent)
}
