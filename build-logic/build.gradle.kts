plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.blossom.plugin)
    implementation(libs.shadow.plugin)
    implementation(libs.unimined.plugin)
    // Unimined only exposes this at runtime, but its mappings DSL extends types from it
    compileOnly(libs.unimined.mapping)
}
