import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.file.FileCollection
import org.gradle.api.internal.file.UnionFileCollection
import org.gradle.api.tasks.SourceSet
import org.gradle.kotlin.dsl.get
import org.gradle.kotlin.dsl.register
import xyz.wagyourtail.unimined.api.minecraft.MinecraftConfig
import xyz.wagyourtail.unimined.api.minecraft.task.RemapJarTask
import xyz.wagyourtail.unimined.api.unimined
import xyz.wagyourtail.unimined.util.sourceSets
import java.io.File
import java.nio.file.Path
import java.util.Properties

const val CALAMUS_GENERATION = 2

// Stonecutter names every version project after its Minecraft version
val Project.minecraftVersion: String get() = name

fun Project.versionProperty(key: String): String {
    val file = rootProject.file("versions/$minecraftVersion/gradle.properties")
    val properties = Properties().apply { file.reader().use(::load) }
    return requireNotNull(properties.getProperty(key)) { "Missing '$key' in $file" }
}

/**
 * Sets up the main source set with vanilla Minecraft and MCP names, so loader classes can't be used in it.
 */
fun Project.configureMinecraft(configure: MinecraftConfig.() -> Unit = {}) {
    val main = sourceSets["main"]
    unimined.minecraft(main) {
        version(minecraftVersion)
        mappings {
            ornitheGenVersion = CALAMUS_GENERATION
            calamus()
            searge()
            mcp("stable", versionProperty("mcpVersion"))
            stubs("searge", "mcp") {
                c("net/minecraft/client/renderer/WorldRenderer", "net/minecraft/client/renderer/WorldRenderer") {
                    m("func_178965_a;()V", "clear")
                }
            }
        }
        // combineWith(main) replays this block on the loader source sets
        if (sourceSet == main) {
            runs.off = true
        }
        defaultRemapJar = false
        configure()
    }
}

/**
 * Adds a source set for a mod loader on top of main, plus the tasks that build its jar.
 * `<loader>DevJar` bundles the classes with MCP names, `remap<Loader>DevJar` makes the distributable jar.
 */
fun Project.configureLoader(id: String, runJava: JavaVersion, configure: MinecraftConfig.() -> Unit): SourceSet {
    val main = sourceSets["main"]
    val sourceSet = sourceSets.create(id)
    configurations["${id}Implementation"].extendsFrom(configurations["implementation"])
    configurations["${id}CompileOnly"].extendsFrom(configurations["compileOnly"])

    val devJar = tasks.register<ShadowJar>("${id}DevJar") {
        group = "build"
        archiveClassifier.set("$id-dev")
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        configurations.set(listOf(project.configurations["shade"]))
        from(sourceSet.output, main.output)
        from(rootProject.files("LICENSE", "NOTICE")) {
            into("META-INF")
        }
    }

    unimined.minecraft(sourceSet) {
        combineWith(main)
        configure()
        runs {
            off = false
            config("client") {
                javaVersion = runJava
                workingDir = rootProject.file("run/$id")
                if (org.gradle.internal.os.OperatingSystem.current().isLinux) {
                    environment("__GL_THREADED_OPTIMIZATIONS", "0")
                }
            }
            config("server") {
                enabled = false
            }
        }
        remap(devJar.get()) {
            asJar {
                archiveClassifier.set(id)
            }
        }
    }

    replacePaths(sourceSet.runtimeClasspath)
    fixIntellijModule(id)

    tasks.named("assemble") {
        dependsOn(tasks.withType(RemapJarTask::class.java))
    }
    return sourceSet
}

/**
 * IntelliJ replaces the dots of a project's name in its module names, but Unimined keeps them. Without a valid module
 * IntelliJ launches with the classpath of the whole project, which includes Gradle's own API from build-logic.
 */
private fun Project.fixIntellijModule(id: String) {
    fun moduleName(projectPath: String) = "${rootProject.name}$projectPath.$id".replace(' ', '_')
    val wrong = "\"${moduleName(path.replace(':', '.'))}\""
    val right = "\"${moduleName(path.replace('.', '_').replace(':', '.'))}\""
    val directory = rootProject.file(".idea/runConfigurations")
    val prefix = "${path.replace(':', '_')}_+$id"

    tasks.named("${id}GenIntellijRuns") {
        doLast {
            directory.listFiles { file -> file.name.startsWith(prefix) && file.extension == "xml" }?.forEach {
                it.writeText(it.readText().replace(wrong, right))
            }
        }
    }
}

private fun Project.replacePaths(files: FileCollection) {
    when (files) {
        is UnionFileCollection -> files.sources.forEach { replacePaths(it) }
        is ConfigurableFileCollection -> if (files.from.any { it is Path }) {
            files.setFrom(files.from.map { if (it is Path) layout.projectDirectory.file(it.toString()) else it })
        }
    }
}

fun accessWidenerToLegacyAT(accessWidener: File, output: File): File {
    val lines = accessWidener.readLines()
        .drop(1)
        .map { it.substringBefore('#').trim() }
        .filter { it.isNotEmpty() }
        .map { line ->
            val parts = line.split(Regex("\\s+"))
            // Forge's public also allows overriding, so "extendable" lines turn into duplicates
            require(parts[0] == "accessible" || parts[0] == "extendable") { "Unsupported access in $accessWidener: $line" }
            val owner = parts[2].replace('/', '.')
            when (parts[1]) {
                "class" -> "public $owner"
                "field" -> "public $owner ${parts[3]}"
                "method" -> "public $owner ${parts[3]}${parts[4]}"
                else -> error("Unsupported entry in $accessWidener: $line")
            }
        }
        .distinct()
    output.parentFile.mkdirs()
    output.writeText(lines.joinToString("\n", postfix = "\n"))
    return output
}
