import org.gradle.api.tasks.bundling.Jar

plugins {
    java
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    testCompileOnly("io.papermc.paper:paper-api:26.3.build.+")
    testRuntimeOnly("io.papermc.paper:paper-api:26.3.build.+")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

val pluginVersion = project.version.toString()

tasks.jar {
    archiveFileName.set("la-challenge.jar")
    exclude("hardcore-plugin.yml")
}

val hardcoreJar = tasks.register<Jar>("hardcoreJar") {
    group = "build"
    description = "Builds the Hardcore-branded variant of the challenge plugin."
    archiveFileName.set("hardcore.jar")
    from(sourceSets.main.get().output) {
        exclude("plugin.yml", "hardcore-plugin.yml")
    }
    from(layout.buildDirectory.file("resources/main/hardcore-plugin.yml")) {
        rename { "plugin.yml" }
    }
    dependsOn(tasks.classes)
}

tasks.assemble {
    dependsOn(hardcoreJar)
}

tasks.processResources {
    filteringCharset = "UTF-8"
    inputs.property("version", pluginVersion)
    filesMatching(listOf("plugin.yml", "hardcore-plugin.yml")) {
        expand("version" to pluginVersion)
    }
}

tasks.test {
    useJUnitPlatform()
}
