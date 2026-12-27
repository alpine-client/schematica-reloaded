import org.gradle.api.Project
import xyz.wagyourtail.unimined.api.minecraft.MinecraftConfig
import xyz.wagyourtail.unimined.api.minecraft.patch.forge.MinecraftForgePatcher
import xyz.wagyourtail.unimined.api.unimined
import java.util.Properties

// Stonecutter names every version project after its Minecraft version
val Project.minecraftVersion: String get() = name

/** A property of the Minecraft version, shared by the root, api and core branches. */
fun Project.versionProperty(key: String): String {
    val file = rootProject.file("versions/$minecraftVersion/gradle.properties")
    val properties = Properties().apply { file.reader().use(::load) }
    return requireNotNull(properties.getProperty(key)) { "Missing '$key' in $file" }
}

/**
 * Sets up Minecraft with Forge and MCP mappings.
 * Must be called exactly once per project: Unimined applies the configuration as soon as the block ends.
 */
fun Project.configureMinecraft(
    forge: MinecraftForgePatcher<*>.() -> Unit = {},
    configure: MinecraftConfig.() -> Unit = {},
) {
    unimined.minecraft {
        version(minecraftVersion)
        mappings {
            searge()
            mcp("stable", versionProperty("mcpVersion"))
        }
        minecraftForge {
            loader(versionProperty("forgeArtifactVersion"))
            forge()
        }
        // Only the root branch produces a distributable jar, see build.gradle.kts
        defaultRemapJar = false
        runs.off = true
        configure()
    }
}
