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
    archiveFileName.set("la-challenge-hub.jar")
}

tasks.processResources {
    filteringCharset = "UTF-8"
    inputs.property("version", pluginVersion)
    filesMatching("plugin.yml") {
        expand("version" to pluginVersion)
    }
}

tasks.test {
    useJUnitPlatform()
}
