import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.jvm.toolchain.JavaLanguageVersion
import java.security.MessageDigest

plugins {
    base
}

allprojects {
    group = "io.github.la.minecraft"
    version = "0.1.0"
}

subprojects {
    plugins.withId("java") {
        extensions.configure<JavaPluginExtension>("java") {
            toolchain.languageVersion.set(JavaLanguageVersion.of(25))
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(25)
    }
}

tasks.register<Exec>("buildSeedfinderTool") {
    group = "minecraft"
    description = "Builds the native cubiomes-backed seedfinder tool."

    inputs.file(layout.projectDirectory.file("tools/seedfinder-cubiomes/seedfinder.c"))
    inputs.file(layout.projectDirectory.file("tools/seedfinder-cubiomes/Makefile"))
    inputs.dir(layout.projectDirectory.dir("third_party/cubiomes"))
    outputs.file(layout.projectDirectory.file("tools/seedfinder-cubiomes/build/seedfinder"))

    commandLine("make", "-C", "tools/seedfinder-cubiomes")
}

tasks.named("assemble") {
    dependsOn("buildSeedfinderTool")
}

val testDiscordBridge = tasks.register<Exec>("testDiscordBridge") {
    group = "verification"
    description = "Runs the dependency-free Discord bridge tests."
    inputs.files(fileTree("discord-bridge") { include("*.mjs") })
    commandLine("node", "--test", "discord-bridge/hardcore-discord-bridge.test.mjs")
}

tasks.named("check") {
    dependsOn(testDiscordBridge)
}

val citizensRuntimeJar = layout.projectDirectory.file(".local-challenge-network/pvp-jars/citizens.jar")
val citizensRuntimeSha256 = "0d96fb8f0a51c4d013cc5ff3fc0bb04c5529732e29d49c667fadc2afc43d520f"
val hardcoreLodRuntimeJar = layout.projectDirectory.file(".local-challenge-network/hardcore-jars/lod-server-support.jar")
val hardcoreLodRuntimeSha512 = "28058b456ee031640dfb5429ec5f52fedeb250cb37d9a7ce07ae79fd5607a49fda63efa5dd8570d13b3223ec0e6841795435ab1dbe57624bcfb4e966a90b04b5"
val hardcoreChunkPreloaderRuntimeJar = layout.projectDirectory.file(".local-challenge-network/hardcore-jars/chunky.jar")
val hardcoreChunkPreloaderRuntimeSha512 = "43ffecc6e6a734b752da41575bbb316526c124c3f878942437d5133c377bfbd9b78bda975520dc074d7158c15dade58a444ccd0fd8d8a25d165b6fc450140422"
val hardcoreXpClumpsRuntimeJar = layout.projectDirectory.file(".local-challenge-network/hardcore-jars/pvp-clumps.jar")
val hardcoreXpClumpsRuntimeSha512 = "d61cdd1bfda63eb7597c356bfc31f073ec3e81511124ada4cdf464fd3b9bd5cd76de3a0d65c38eae65190a324d974c22b7050e83fa26bd394035452841a0f4b0"

val validateCitizensRuntimeJar = tasks.register("validateCitizensRuntimeJar") {
    group = "minecraft"
    description = "Validates the separately supplied Citizens runtime jar."

    doLast {
        if (!citizensRuntimeJar.asFile.isFile) {
            throw GradleException(
                "Missing Citizens runtime jar: ${citizensRuntimeJar.asFile}. " +
                    "Supply Citizens separately at .local-challenge-network/pvp-jars/citizens.jar; this task does not download it."
            )
        }
        val actualHash = MessageDigest.getInstance("SHA-256")
            .digest(citizensRuntimeJar.asFile.readBytes())
            .joinToString("") { "%02x".format(it) }
        if (actualHash != citizensRuntimeSha256) {
            throw GradleException(
                "Citizens runtime jar has unexpected SHA-256: $actualHash. " +
                    "Expected Citizens 2.0.44-b4262 ($citizensRuntimeSha256)."
            )
        }
    }
}

val validateHardcoreLodRuntimeJar = tasks.register("validateHardcoreLodRuntimeJar") {
    group = "minecraft"
    description = "Validates the separately supplied Hardcore LOD Server Support runtime jar."

    doLast {
        if (!hardcoreLodRuntimeJar.asFile.isFile) {
            throw GradleException(
                "Missing Hardcore LOD runtime jar: ${hardcoreLodRuntimeJar.asFile}. " +
                    "Supply LOD Server Support separately at .local-challenge-network/hardcore-jars/lod-server-support.jar; this task does not download it."
            )
        }
        val actualHash = MessageDigest.getInstance("SHA-512")
            .digest(hardcoreLodRuntimeJar.asFile.readBytes())
            .joinToString("") { "%02x".format(it) }
        if (actualHash != hardcoreLodRuntimeSha512) {
            throw GradleException(
                "Hardcore LOD runtime jar has unexpected SHA-512: $actualHash. " +
                    "Expected LOD Server Support 0.5.1 for Paper 26.1.2 ($hardcoreLodRuntimeSha512)."
            )
        }
    }
}

val validateHardcoreChunkPreloaderRuntimeJar = tasks.register("validateHardcoreChunkPreloaderRuntimeJar") {
    group = "minecraft"
    description = "Validates the separately supplied Hardcore Chunky runtime jar."

    doLast {
        if (!hardcoreChunkPreloaderRuntimeJar.asFile.isFile) {
            throw GradleException(
                "Missing Hardcore Chunky runtime jar: ${hardcoreChunkPreloaderRuntimeJar.asFile}. " +
                    "Supply Chunky separately at .local-challenge-network/hardcore-jars/chunky.jar; this task does not download it."
            )
        }
        val actualHash = MessageDigest.getInstance("SHA-512")
            .digest(hardcoreChunkPreloaderRuntimeJar.asFile.readBytes())
            .joinToString("") { "%02x".format(it) }
        if (actualHash != hardcoreChunkPreloaderRuntimeSha512) {
            throw GradleException(
                "Hardcore Chunky runtime jar has unexpected SHA-512: $actualHash. " +
                    "Expected Chunky 1.5.3 ($hardcoreChunkPreloaderRuntimeSha512)."
            )
        }
    }
}

val validateHardcoreXpClumpsRuntimeJar = tasks.register("validateHardcoreXpClumpsRuntimeJar") {
    group = "minecraft"
    description = "Validates the separately supplied Hardcore PVP Clumps runtime jar."

    doLast {
        if (!hardcoreXpClumpsRuntimeJar.asFile.isFile) {
            throw GradleException(
                "Missing Hardcore PVP Clumps runtime jar: ${hardcoreXpClumpsRuntimeJar.asFile}. " +
                    "Supply PVP Clumps separately at .local-challenge-network/hardcore-jars/pvp-clumps.jar; this task does not download it."
            )
        }
        val actualHash = MessageDigest.getInstance("SHA-512")
            .digest(hardcoreXpClumpsRuntimeJar.asFile.readBytes())
            .joinToString("") { "%02x".format(it) }
        if (actualHash != hardcoreXpClumpsRuntimeSha512) {
            throw GradleException(
                "Hardcore PVP Clumps runtime jar has unexpected SHA-512: $actualHash. " +
                    "Expected PVP Clumps 1.0.3 ($hardcoreXpClumpsRuntimeSha512)."
            )
        }
    }
}

tasks.register<Copy>("installLocalNetworkPlugins") {
    group = "minecraft"
    description = "Copies built plugin jars into .local-challenge-network for local testing."

    dependsOn(":challenge-plugin:jar", ":challenge-plugin:hardcoreJar", ":lobby-plugin:jar", ":pvp-plugin:jar", ":velocity-plugin:jar", "buildSeedfinderTool", validateCitizensRuntimeJar, validateHardcoreLodRuntimeJar, validateHardcoreChunkPreloaderRuntimeJar, validateHardcoreXpClumpsRuntimeJar)

    doFirst {
        val runDirectory = layout.projectDirectory.dir(".local-challenge-network/run").asFile
        val running = listOf("lobby.pid", "velocity.pid").mapNotNull { name ->
            val pidFile = runDirectory.resolve(name)
            val pid = pidFile.takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull() ?: return@mapNotNull null
            ProcessHandle.of(pid).filter(ProcessHandle::isAlive).map { "$name ($pid)" }.orElse(null)
        }
        if (running.isNotEmpty()) {
            throw GradleException(
                "Refusing to replace loaded plugin jars while the local network is running: ${running.joinToString()}. " +
                    "Run .local-challenge-network/stop-network.sh first."
            )
        }
    }

    into(layout.projectDirectory.dir(".local-challenge-network"))

    from(project(":challenge-plugin").tasks.named<Jar>("jar")) {
        into("plugin-jars")
    }
    from(project(":challenge-plugin").tasks.named<Jar>("jar")) {
        into("templates/challenge-paper-26.3/plugins")
    }
    from(project(":challenge-plugin").tasks.named<Jar>("hardcoreJar")) {
        into("hardcore-jars")
    }
    from(project(":lobby-plugin").tasks.named<Jar>("jar")) {
        into("servers/lobby/plugins")
    }
    from(project(":pvp-plugin").tasks.named<Jar>("jar")) {
        into("pvp-jars")
    }
    from(project(":velocity-plugin").tasks.named<Jar>("jar")) {
        into("velocity/plugins")
    }
    from(layout.projectDirectory.file("tools/seedfinder-cubiomes/build/seedfinder")) {
        into("tools/seedfinder")
    }
    doLast {
        layout.projectDirectory.file(".local-challenge-network/tools/seedfinder/seedfinder").asFile.setExecutable(true, false)
        val pvpPlugins = layout.projectDirectory.dir(".local-challenge-network/instances/pvp/plugins").asFile
        if (pvpPlugins.isDirectory) {
            copy {
                from(project(":pvp-plugin").tasks.named<Jar>("jar"))
                from(citizensRuntimeJar)
                into(pvpPlugins)
            }
        }
        val hardcorePlugins = layout.projectDirectory.dir(".local-challenge-network/instances/hardcore/plugins").asFile
        if (hardcorePlugins.isDirectory) {
            copy {
                from(project(":challenge-plugin").tasks.named<Jar>("hardcoreJar"))
                from(hardcoreLodRuntimeJar)
                from(hardcoreChunkPreloaderRuntimeJar)
                from(hardcoreXpClumpsRuntimeJar)
                into(hardcorePlugins)
            }
            hardcorePlugins.resolve("la-challenge.jar").delete()
            val legacyData = hardcorePlugins.resolve("LaChallengePlugin")
            val hardcoreData = hardcorePlugins.resolve("Hardcore")
            if (legacyData.isDirectory && !hardcoreData.exists() && !legacyData.renameTo(hardcoreData)) {
                throw GradleException("Could not migrate the local Hardcore plugin data directory.")
            }
        }
    }

    finalizedBy("updateLocalPluginCatalog")
}

tasks.register("updateLocalPluginCatalog") {
    group = "minecraft"
    description = "Registers local challenge plugin jars in .local-challenge-network/plugin-catalog.json."

    val catalogFile = layout.projectDirectory.file(".local-challenge-network/plugin-catalog.json")
    inputs.files(layout.projectDirectory.dir(".local-challenge-network/plugin-jars"))
    inputs.files(layout.projectDirectory.dir(".local-challenge-network/pvp-jars"))
    inputs.files(layout.projectDirectory.dir(".local-challenge-network/hardcore-jars"))
    outputs.file(catalogFile)

    doLast {
        val file = catalogFile.asFile
        if (!file.isFile) {
            logger.lifecycle("No local plugin catalog found at ${file}. Run the network setup script first.")
            return@doLast
        }

        val parsed = JsonSlurper().parse(file) as Map<*, *>
        val catalog = linkedMapOf<String, Any?>()
        parsed.forEach { (key, value) ->
            if (key is String) {
                catalog[key] = value
            }
        }
        catalog["plugins"] = listOf(
            linkedMapOf(
                "id" to "la-challenge",
                "path" to "plugin-jars/la-challenge.jar",
                "type" to "paper",
                "module" to "challenge-plugin"
            )
        )
        catalog["pvp_plugins"] = listOf(
            linkedMapOf(
                "id" to "la-pvp",
                "path" to "pvp-jars/la-pvp.jar",
                "type" to "paper",
                "module" to "pvp-plugin"
            ),
            linkedMapOf(
                "id" to "citizens",
                "path" to "pvp-jars/citizens.jar",
                "type" to "paper",
                "runtime" to true,
                "version" to "2.0.44-b4262",
                "sha256" to citizensRuntimeSha256
            )
        )
        catalog["hardcore_plugins"] = listOf(
            linkedMapOf(
                "id" to "lod-server-support",
                "path" to "hardcore-jars/lod-server-support.jar",
                "type" to "paper",
                "runtime" to true,
                "version" to "0.5.1+26.1.2",
                "sha512" to hardcoreLodRuntimeSha512
            ),
            linkedMapOf(
                "id" to "chunky",
                "path" to "hardcore-jars/chunky.jar",
                "type" to "paper",
                "runtime" to true,
                "version" to "1.5.3",
                "sha512" to hardcoreChunkPreloaderRuntimeSha512
            ),
            linkedMapOf(
                "id" to "pvp-clumps",
                "path" to "hardcore-jars/pvp-clumps.jar",
                "type" to "paper",
                "runtime" to true,
                "version" to "1.0.3",
                "sha512" to hardcoreXpClumpsRuntimeSha512
            )
        )

        file.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(catalog)) + "\n")
    }
}
