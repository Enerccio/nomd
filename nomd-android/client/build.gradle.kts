// The client of a server, on the protocol: the HTTP API with the login, the offline copies and the outbox, and the logic without a
// screen (formulas, orders, Health). Plain Kotlin (OkHttp behind HttpTransport), so its tests run on the JVM with a fake server.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    api(project(":protocol"))
    api(libs.coroutines.core)
    implementation(libs.okhttp)
    testImplementation(kotlin("test"))
    testImplementation(libs.coroutines.test)
}

tasks.test { useJUnitPlatform() }
