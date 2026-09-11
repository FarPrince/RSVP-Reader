plugins {
    kotlin("jvm") version "2.2.21"
    kotlin("plugin.serialization") version "2.2.21"
}

group = "io.github.farprince.rsvpreader"
version = "1.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    // Chapter (table-of-contents) JSON, stored in the library's chaptersJson column.
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jsoup:jsoup:1.23.2")
    // Faithful Kotlin port of Mozilla Readability.js for the URL/HTML path.
    // Pulls a stale transitive jsoup (1.11.2) that our explicit 1.23.2 wins over,
    // and slf4j-api (no-ops without a binding, which is fine here and on Android).
    implementation("net.dankito.readability4j:readability4j:1.0.8")
    // okhttp 4.x (pure-JVM jar, minSdk 21). okhttp 5.x publishes an Android
    // variant whose AAR metadata demands compileSdk 37, which would drag the
    // whole app's compileSdk/AGP forward for no functional gain here.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    jvmToolchain(21)
}

tasks.test {
    useJUnitPlatform()
}
