import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
    id("org.jetbrains.compose") version "1.12.2"
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.xerial:sqlite-jdbc:3.54.1.0")
    implementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")
    implementation("javazoom:jlayer:1.0.1")
    implementation("org.json:json:20250517")
}

// AssetManager.list() reads this index, since a jar on the classpath cannot be listed.
val assetIndex by tasks.registering {
    val src = layout.projectDirectory.dir("src/main/resources/assets")
    val out = layout.buildDirectory.dir("generated/assetIndex")
    inputs.dir(src)
    outputs.dir(out)
    doLast {
        val root = src.asFile
        val lines = root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath }.sorted().toList()
        val f = out.get().file("assets/index.txt").asFile
        f.parentFile.mkdirs()
        f.writeText(lines.joinToString("\n") + "\n")
    }
}
sourceSets.main { resources.srcDir(assetIndex) }

compose.desktop {
    application {
        mainClass = "wrklabs.chess.MainKt"
        jvmArgs += listOf("-Xmx2g")
        nativeDistributions {
            // Stockfish 19 (appres/linux-x64/stockfish) ships inside the package.
            appResourcesRootDir.set(project.layout.projectDirectory.dir("appres"))
            targetFormats(TargetFormat.Deb)
            packageName = "chess-reviews"
            packageVersion = "1.7.0"
            description = "Chess Reviews for the Linux desktop"
            modules("java.sql", "jdk.unsupported")
            linux {
                iconFile.set(project.file("icon.png"))
                shortcut = true
                appCategory = "games"
                menuGroup = "Game;BoardGame"
            }
        }
    }
}

dependencies {
    testImplementation(kotlin("test"))
    testImplementation(compose.desktop.uiTestJUnit4)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
}
