plugins {
    id("dev.kikugie.stonecutter")
    // Puts the build-logic plugins (Unimined, Shadow, Blossom) on every version project's classpath
    id("schematica.minecraft-conventions") apply false
}

stonecutter active "1.8.9"
