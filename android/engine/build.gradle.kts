plugins {
    kotlin("jvm") version "2.2.21"
}

group = "io.github.farprince.rsvpreader"
version = "1.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    implementation("org.jsoup:jsoup:1.23.2")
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
