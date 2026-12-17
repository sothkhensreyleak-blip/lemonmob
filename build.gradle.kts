plugins {
    id("java")
    id("com.gradleup.shadow") version "8.3.5"
}

group = "com.lemonmob"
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
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.shadowJar {
    archiveBaseName.set("LemonMob")
    archiveClassifier.set("")
    archiveVersion.set("1.0.0")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
