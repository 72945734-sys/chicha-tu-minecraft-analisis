plugins {
    java
}

group = "com.elfr8d"
version = "1.0.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    compileOnly(fileTree("../server-local/plugins") {
        include("Vault*.jar", "worldguard*.jar", "worldedit*.jar", "packetevents*.jar")
    })
    compileOnly(files("../server-local/libraries/org/xerial/sqlite-jdbc/3.49.1.0/sqlite-jdbc-3.49.1.0.jar"))

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation(files("../server-local/libraries/org/xerial/sqlite-jdbc/3.49.1.0/sqlite-jdbc-3.49.1.0.jar"))
    testImplementation("io.papermc.paper:paper-api:26.3.build.+")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
    options.compilerArgs.add("-Xlint:deprecation")
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    archiveBaseName.set("CustomFrames")
    archiveVersion.set("")
}

val deployPlugin by tasks.registering(Copy::class) {
    group = "deployment"
    description = "Copies CustomFrames.jar directly into server-local/plugins/"
    dependsOn(tasks.jar)
    from(tasks.jar.flatMap { it.archiveFile })
    into(file("../server-local/plugins"))
}

tasks.build {
    finalizedBy(deployPlugin)
}
