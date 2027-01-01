plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

// the Paper to compile against and to start with runServer, the oldest one supported
val minecraft = "1.21.11"

val rookApi = "ac.rook:rook-api:1.0.0"
val polarApi = "top.polar:api:2.4.5"

repositories {
    mavenCentral()
    maven("https://repo.polar.top/repository/polar/") {
        content { includeGroup("top.polar") }
    }
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly(rookApi)
    testImplementation(rookApi)
    compileOnly(polarApi)
    testImplementation(polarApi)
    compileOnly("io.papermc.paper:paper-api:$minecraft-R0.1-SNAPSHOT")

    // Paper ships these two, so they are the versions of its build and not in the jar
    val sqlite = "org.xerial:sqlite-jdbc:3.49.1.0"
    val mysql = "com.mysql:mysql-connector-j:9.2.0"
    compileOnly(sqlite)
    compileOnly(mysql)
    testImplementation(sqlite)
    testImplementation(mysql)

    implementation("org.mariadb.jdbc:mariadb-java-client:3.5.11") { isTransitive = false }
    implementation("org.postgresql:postgresql:42.7.15") { isTransitive = false }

    testImplementation("io.papermc.paper:paper-api:$minecraft-R0.1-SNAPSHOT")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-classfile", "-Werror"))
    }

    processResources {
        val version = project.version.toString()
        inputs.property("version", version)
        filesMatching("paper-plugin.yml") { expand("version" to version) }
    }

    jar {
        archiveClassifier = "plain"
    }

    shadowJar {
        archiveClassifier = ""
        relocate("org.mariadb.jdbc", "io.github.theonx.rooklogs.lib.mariadb")
        relocate("org.postgresql", "io.github.theonx.rooklogs.lib.postgresql")
        // opened by their classes, so no other plugin gets them from DriverManager
        exclude("META-INF/services/java.sql.Driver")
        exclude("module-info.class", "META-INF/versions/*/module-info.class", "META-INF/LICENSE")
        // the MariaDB driver finds its parts by these
        mergeServiceFiles()
        filesMatching("META-INF/services/**") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
        from("LICENSE") { into("META-INF/licenses/rooklogs") }
        from("licenses") { into("META-INF/licenses") }
    }

    assemble {
        dependsOn(shadowJar)
    }

    test {
        useJUnitPlatform { excludeTags("docker") }
    }

    register<Test>("databaseTest") {
        description = "Runs the tests against MariaDB, MySQL and PostgreSQL in Docker."
        group = "verification"
        testClassesDirs = sourceSets.test.get().output.classesDirs
        classpath = sourceSets.test.get().runtimeClasspath
        useJUnitPlatform { includeTags("docker") }
        systemProperty("junit.jupiter.execution.parallel.enabled", "true")
        systemProperty("junit.jupiter.execution.parallel.config.strategy", "fixed")
        systemProperty("junit.jupiter.execution.parallel.config.fixed.parallelism", "7")
        // the servers are not an input Gradle knows of
        outputs.upToDateWhen { false }
    }

    runServer {
        minecraftVersion(minecraft)
    }
}
