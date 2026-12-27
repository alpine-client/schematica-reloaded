plugins {
    id("schematica.minecraft-conventions")
    id("com.gradleup.shadow")
    id("net.kyori.blossom")
}

val modId = property("modId").toString()
val widener = rootProject.file("src/main/resources/$modId.accesswidener")
// Generated from the access widener while configuring, because Unimined needs it to set up Minecraft.
// Not in the build directory, as "clean" would delete it before it gets packed into the jar
val transformer = file(".gradle/accesstransformer/${modId}_at.cfg")

val modProperties = mapOf(
    "modId" to modId,
    "modName" to property("modName").toString(),
    "modVersion" to version.toString(),
    "minecraftVersion" to minecraftVersion,
)

val shade: Configuration = configurations.create("shade") {
    isCanBeConsumed = false
    isTransitive = false
}
configurations.implementation { extendsFrom(shade) }

repositories {
    exclusiveContent {
        forRepository { maven("https://pkgs.dev.azure.com/djtheredstoner/DevAuth/_packaging/public/maven/v1/") }
        filter { includeGroup("me.djtheredstoner") }
    }
    exclusiveContent {
        forRepository { maven("https://maven.ornithemc.net/releases") }
        filter { includeGroupAndSubgroups("net.ornithemc") }
    }
    exclusiveContent {
        forRepository { maven("https://maven.quiltmc.org/repository/release") }
        filter { includeGroupAndSubgroups("org.quiltmc") }
    }
}

dependencies {
    shade(project(":core:$minecraftVersion"))
    shade(project(":api:$minecraftVersion"))
}

base {
    archivesName = "$modId-mc$minecraftVersion"
}

configureMinecraft {
    accessWidener {
        accessWidener(widener)
    }
}

val forge = configureLoader("forge", runJava = JavaVersion.VERSION_1_8) {
    minecraftForge {
        loader(versionProperty("forgeArtifactVersion"))
        accessTransformer(accessWidenerToLegacyAT(widener, transformer))
    }
    // DevAuth crashes the game when it's enabled without an account, so only force it on when one is chosen
    providers.gradleProperty("devauth.account").orNull?.let { account ->
        runs.config("client") {
            jvmArgs("-Ddevauth.enabled=true", "-Ddevauth.account=$account")
        }
    }
}

// Unimined remaps the Ornithe Standard Libraries for compiling, but not their class tweakers.
// Running needs the original jars, which Fabric Loader remaps by itself
val oslCompile: Configuration = configurations.create("oslCompile") {
    isCanBeConsumed = false
    isTransitive = false
}
val oslRuntime: Configuration = configurations.create("oslRuntime") {
    isCanBeConsumed = false
    isTransitive = false
}

dependencies {
    oslCompile(libs.bundles.osl)
    oslRuntime(libs.bundles.osl)
}

val prepareOsl = tasks.register<Sync>("prepareOsl") {
    from(oslRuntime)
    into(layout.buildDirectory.dir("osl"))
}

// The mod only needs Java 8, but other Ornithe mods might need Java 25
configureLoader("ornithe", runJava = JavaVersion.VERSION_25) {
    fabric {
        loader(libs.versions.fabric.loader.get())
        accessWidener(widener)
        prodNamespace("calamus")
        customIntermediaries = true
    }
    mods {
        remap(oslCompile)
    }
    // Part of the pre-run task, because that's the only one IntelliJ's run configurations execute
    runs.preLaunch("client", prepareOsl.name)
    runs.config("client") {
        jvmArgs(
            "-Dfabric.addMods=${layout.buildDirectory.dir("osl").get().asFile}",
            // LWJGL and Netty use these, which newer Java versions warn about
            "--enable-native-access=ALL-UNNAMED",
            "--sun-misc-unsafe-memory-access=allow",
        )
    }
}

tasks.named<Jar>("remapOrnitheDevJar") {
    manifest.attributes("Calamus-Generation" to CALAMUS_GENERATION.toString())
}

configurations["ornitheCompileOnly"].extendsFrom(oslCompile)

dependencies {
    "forgeRuntimeOnly"(libs.devauth.forge.legacy)

    "ornitheCompileOnly"(libs.ornithe.brigadier)
    "ornitheRuntimeOnly"(libs.bundles.ornithe.libraries)
}

sourceSets.main {
    blossom.javaSources {
        templates(rootProject.file("src/main/java-templates"))
        modProperties.forEach { (key, value) -> property(key, value) }
    }
}

// Legacy FML only finds mcmod.info and assets next to the class with @Mod
forge.output.setResourcesDir(layout.buildDirectory.dir("classes/java/forge"))

tasks.named<ProcessResources>("processForgeResources") {
    from(sourceSets.main.get().resources)
    val properties = modProperties + ("forgeVersion" to versionProperty("forgeVersion"))
    inputs.properties(properties)
    filesMatching("mcmod.info") {
        expand(properties)
    }
}

tasks.named<ProcessResources>("processOrnitheResources") {
    inputs.properties(modProperties)
    filesMatching("fabric.mod.json") {
        expand(modProperties)
    }
}

tasks.jar {
    enabled = false
}

tasks.shadowJar {
    enabled = false
}

tasks.named<Jar>("forgeDevJar") {
    exclude("*.accesswidener")
    from(transformer) {
        into("META-INF")
    }
    manifest.attributes(
        "FMLAT" to "${modId}_at.cfg",
        "ModSide" to "CLIENT",
        "ForceLoadAsMod" to "true",
    )
}
