// The protocol's types, generated from the JSON Schemas (src/main/kotlin/.../generated, written by KotlinGenerator in nomd-protocol:
// mvn -Pkotlin process-test-classes -pl nomd-protocol) and the hand-written NomdJson. Plain Kotlin: no Android in it.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
    explicitApi()
}

dependencies {
    api(libs.serialization.json)
    testImplementation(kotlin("test"))
}

tasks.test { useJUnitPlatform() }
