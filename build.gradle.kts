import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import proguard.gradle.ProGuardTask

buildscript {
    repositories {
        mavenCentral()
    }
    dependencies {
        classpath("com.guardsquare:proguard-gradle:7.6.1")
    }
}

plugins {
    java
    `maven-publish`
    id("com.gradleup.shadow") version "9.2.2"
}

group = "net.bowlmc.duels"
version = "0.1.0"

// Version de BowlKit que lleva este plugin dentro.
val bowlkit = "net.bowlmc:bowlkit:0.1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    // BowlKit: del registro privado si hay token (gpr.user y gpr.key en ~/.gradle/gradle.properties) y, si no esta
    // ahi, de esta maquina (./gradlew publishToMavenLocal en su repositorio).
    if (providers.gradleProperty("gpr.key").isPresent) {
        maven("https://maven.pkg.github.com/Bowl-MC/BowlKit") {
            content { includeGroup("net.bowlmc") }
            credentials {
                username = providers.gradleProperty("gpr.user").get()
                password = providers.gradleProperty("gpr.key").get()
            }
        }
    }
    mavenLocal { content { includeGroup("net.bowlmc") } }
    // APIs de los enganches de BowlKit, solo para compilar.
    maven("https://repo.extendedclip.com/releases/") { content { includeGroup("me.clip") } }
    maven("https://maven.enginehub.org/repo/") { content { includeGroupByRegex("com\\.sk89q.*") } }
    maven("https://jitpack.io") {
        content {
            includeGroup("com.github.MilkBowl")
            includeGroup("com.gitlab.ruany")
        }
    }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
    implementation(bowlkit)

    testImplementation("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core:3.27.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("org.xerial:sqlite-jdbc:3.47.1.0")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

// Clave publica de las licencias: -Pbowl.license.publicKey=..., o la misma linea en ~/.gradle/gradle.properties.
val licenseKey = providers.gradleProperty("bowl.license.publicKey").map { it.trim() }.orElse("")

val generateLicenseKey by tasks.registering {
    val out = layout.buildDirectory.dir("generated/license")
    inputs.property("key", licenseKey)
    outputs.dir(out)
    doLast {
        val key = licenseKey.get()
        // Se mira antes de escribirla en ningun sitio, y el error no la repite: alguien pudo poner la privada.
        if (key.isNotEmpty() && runCatching {
                KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(key)))
            }.isFailure
        ) {
            throw GradleException("El valor de bowl.license.publicKey no es una clave publica Ed25519.")
        }
        out.get().file("net/bowlmc/duels/LicenseKey.java").asFile.apply { parentFile.mkdirs() }.writeText(
            """
            package net.bowlmc.duels;

            /** Generada al compilar. */
            final class LicenseKey {
                static final String PUBLIC = "$key";

                private LicenseKey() {
                }
            }
            """.trimIndent() + "\n",
        )
    }
}
sourceSets.main { java.srcDir(generateLicenseKey) }

val requireLicenseKey by tasks.registering {
    doLast {
        if (licenseKey.get().isEmpty()) {
            throw GradleException(
                "Falta la clave publica de las licencias: sin ella no se compila el jar de produccion.\n" +
                    "Pon la linea bowl.license.publicKey=... en ~/.gradle/gradle.properties, o pasala con -P.\n" +
                    "La clave se crea con ./licencias.sh en el repositorio de BowlKit (esta en su README).",
            )
        }
    }
}

// Sin BowlKit dentro no sirve en un servidor: se deja con otro nombre.
tasks.jar { archiveClassifier = "thin" }

tasks.shadowJar {
    archiveClassifier = ""
    relocate("net.bowlmc.kit", "net.bowlmc.duels.kit")
    exclude("META-INF/proguard/**", "META-INF/maven/**")
}

// Jar ofuscado: es el artefacto que se instala en el servidor.
val obfuscate by tasks.registering(ProGuardTask::class) {
    dependsOn(requireLicenseKey, tasks.shadowJar)
    val inJar = tasks.shadowJar.flatMap { it.archiveFile }
    injars(inJar)
    outjars(layout.buildDirectory.file("libs/BowlDuels-${project.version}-obf.jar"))
    libraryjars(configurations.compileClasspath)
    libraryjars(javaToolchains.launcherFor(java.toolchain).map {
        File(it.metadata.installationPath.asFile, "jmods")
    })
    configuration("proguard-rules.pro")
    // Las reglas que trae BowlKit para su propio codigo.
    configuration(configurations.runtimeClasspath.map { cp ->
        zipTree(cp.single { it.name.startsWith("bowlkit-") }).matching { include("META-INF/proguard/bowlkit.pro") }
    })
    printmapping(layout.buildDirectory.file("proguard/mapping.txt"))
}

// Lo que otro plugin necesita para compilar contra BowlDuels: solo el paquete api.
val apiJar by tasks.registering(Jar::class) {
    archiveBaseName = "bowlduels-api"
    from(sourceSets.main.get().output) { include("net/bowlmc/duels/api/**") }
}

// ./gradlew publishToMavenLocal deja net.bowlmc:bowlduels-api en esta maquina.
publishing {
    publications {
        create<MavenPublication>("api") {
            groupId = "net.bowlmc"
            artifactId = "bowlduels-api"
            artifact(apiJar)
        }
    }
}

tasks.assemble {
    dependsOn(obfuscate, apiJar)
}
