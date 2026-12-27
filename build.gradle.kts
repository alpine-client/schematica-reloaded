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

dependencies {
    "forgeRuntimeOnly"(libs.devauth.forge.legacy)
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
