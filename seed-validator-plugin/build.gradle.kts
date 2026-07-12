plugins {
    java
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.+")
}

val pluginVersion = project.version.toString()

tasks.jar {
    archiveFileName.set("la-seed-validator.jar")
}

tasks.processResources {
    filteringCharset = "UTF-8"
    inputs.property("version", pluginVersion)
    filesMatching("plugin.yml") {
        expand("version" to pluginVersion)
    }
}
