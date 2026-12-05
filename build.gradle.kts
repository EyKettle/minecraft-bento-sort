plugins {
    id("net.fabricmc.fabric-loom") version "1.19-SNAPSHOT"
    `java-library`
}

group = "io.github.eykettle"
version = "0.1.0"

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
    filesMatching("fabric.mod.json") {
        expand("version" to project.version)
    }
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}
