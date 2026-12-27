import xyz.wagyourtail.unimined.api.minecraft.task.RemapJarTask

plugins {
    id("schematica.minecraft-conventions")
    id("com.gradleup.shadow")
    id("net.kyori.blossom")
}

val modId = property("modId").toString()

val modProperties = mapOf(
    "modId" to modId,
    "modName" to property("modName").toString(),
    "modVersion" to version.toString(),
    "minecraftVersion" to minecraftVersion,
    "forgeVersion" to versionProperty("forgeVersion"),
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

    runtimeOnly(libs.devauth.forge.legacy)
}

base {
    archivesName = "$modId-mc$minecraftVersion"
}

configureMinecraft(
    forge = { accessTransformer(rootProject.file("src/main/resources/META-INF/${modId}_at.cfg")) },
) {
    runs {
        off = false
        config("client") {
            javaVersion = JavaVersion.VERSION_1_8
            workingDir = rootProject.file("run")
            jvmArgs("-Ddevauth.enabled=true")
            if (org.gradle.internal.os.OperatingSystem.current().isLinux) {
                environment("__GL_THREADED_OPTIMIZATIONS", "0")
            }
        }
        config("server") {
            enabled = false
        }
    }
    remap(tasks.shadowJar.get()) {
        asJar {
            archiveClassifier = ""
        }
    }
}

sourceSets.main {
    blossom.javaSources {
        templates(rootProject.file("src/main/java-templates"))
        modProperties.forEach { (key, value) -> property(key, value) }
    }
    // Legacy FML only finds mcmod.info and assets next to the mod's classes
    output.setResourcesDir(layout.buildDirectory.dir("classes/java/main"))
}

tasks.processResources {
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    inputs.properties(modProperties)
    filesMatching("mcmod.info") {
        expand(modProperties)
    }
}

tasks.jar {
    archiveClassifier = "slim"
}

tasks.shadowJar {
    archiveClassifier = "dev"
    configurations = listOf(shade)
    from(rootProject.files("LICENSE", "NOTICE")) {
        into("META-INF")
    }
    manifest.attributes(
        "FMLAT" to "${modId}_at.cfg",
        "ModSide" to "CLIENT",
        "ForceLoadAsMod" to "true",
    )
}

tasks.assemble {
    dependsOn(tasks.withType<RemapJarTask>())
}
