import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.jvm.toolchain.JavaLanguageVersion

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

tasks.register<Copy>("installLocalNetworkPlugins") {
    group = "minecraft"
    description = "Copies built plugin jars into .local-challenge-network for local testing."

    dependsOn(":challenge-plugin:jar", ":lobby-plugin:jar", ":pvp-plugin:jar", ":seed-validator-plugin:jar", ":velocity-plugin:jar", "buildSeedfinderTool")

    into(layout.projectDirectory.dir(".local-challenge-network"))

    from(project(":challenge-plugin").tasks.named<Jar>("jar")) {
        into("plugin-jars")
    }
    from(project(":challenge-plugin").tasks.named<Jar>("jar")) {
        into("templates/challenge-paper-26.1.2/plugins")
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
    from(project(":seed-validator-plugin").tasks.named<Jar>("jar")) {
        into("tools/seed-validator")
    }

    doLast {
        layout.projectDirectory.file(".local-challenge-network/tools/seedfinder/seedfinder").asFile.setExecutable(true, false)
        val pvpPlugins = layout.projectDirectory.dir(".local-challenge-network/instances/pvp/plugins").asFile
        if (pvpPlugins.isDirectory) {
            copy {
                from(project(":pvp-plugin").tasks.named<Jar>("jar"))
                into(pvpPlugins)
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
            )
        )

        file.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(catalog)) + "\n")
    }
}
