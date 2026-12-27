plugins {
    `java-library`
    id("xyz.wagyourtail.unimined")
}

// Don't set a shared group. Every branch's project is named after the Minecraft version, so the default
// path-based group is all that keeps Gradle from treating them as the same module
version = rootProject.property("modVersion").toString()

repositories {
    mavenCentral()
}

dependencies {
    compileOnly(versionCatalogs.named("libs").findLibrary("jsr305").get())
}

java {
    // --release needs JDK 9+; the emitted bytecode stays at Java 8
    toolchain.languageVersion = JavaLanguageVersion.of(21)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = Charsets.UTF_8.name()
    options.release = 8
    options.compilerArgs.add("-Xlint:-options")
}
