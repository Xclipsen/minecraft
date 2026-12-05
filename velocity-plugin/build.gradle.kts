plugins {
    java
}

dependencies {
    compileOnly("com.velocitypowered:velocity-api:4.2.0")
    annotationProcessor("com.velocitypowered:velocity-api:4.2.0")
}

tasks.jar {
    archiveFileName.set("la-challenge-proxy.jar")
}
