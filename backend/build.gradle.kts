plugins {
    java
    jacoco
    id("org.springframework.boot")
}

java.toolchain.languageVersion = JavaLanguageVersion.of(21)

val testSupport by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[testSupport.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
configurations[testSupport.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())

val integrationTest by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
val acceptanceTest by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}

// Local demo tooling is excluded from the production application/JAR.
val demo by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[demo.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
configurations[demo.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())

listOf(integrationTest, acceptanceTest).forEach {
    it.compileClasspath += testSupport.output
    it.runtimeClasspath += testSupport.output
    configurations[it.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
    configurations[it.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())
}

dependencies {
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation(platform("org.springframework.ai:spring-ai-bom:" + providers.gradleProperty("springAiVersion").get()))
    implementation("org.springframework.ai:spring-ai-starter-model-openai")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    implementation("org.mapstruct:mapstruct:1.6.3")
    compileOnly("org.projectlombok:lombok")
    annotationProcessor(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    annotationProcessor("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok-mapstruct-binding:0.2.0")
    annotationProcessor("org.mapstruct:mapstruct-processor:1.6.3")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    add(demo.implementationConfigurationName, "org.testcontainers:testcontainers-postgresql")
    add(testSupport.implementationConfigurationName, "org.testcontainers:testcontainers-postgresql")
    add(integrationTest.implementationConfigurationName, "org.testcontainers:testcontainers-postgresql")
    add(acceptanceTest.implementationConfigurationName, "org.testcontainers:testcontainers-postgresql")
    add(acceptanceTest.implementationConfigurationName, "org.junit.platform:junit-platform-suite")
    add(acceptanceTest.implementationConfigurationName, platform("io.cucumber:cucumber-bom:" + providers.gradleProperty("cucumberVersion").get()))
    add(acceptanceTest.implementationConfigurationName, "io.cucumber:cucumber-java")
    add(acceptanceTest.implementationConfigurationName, "io.cucumber:cucumber-junit-platform-engine")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

fun registerSuite(sourceSet: SourceSet) = tasks.register<Test>(sourceSet.name) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = sourceSet.output.classesDirs
    classpath = sourceSet.runtimeClasspath
    shouldRunAfter(tasks.test)
}

val integrationSuite = registerSuite(integrationTest)
val acceptanceSuite = registerSuite(acceptanceTest)
val testSuites = listOf(tasks.test, integrationSuite, acceptanceSuite)
val businessClasses = sourceSets.main.get().output.classesDirs.asFileTree.matching {
    include("**/domain/**", "**/application/**")
}

tasks.jacocoTestReport {
    dependsOn(testSuites)
    executionData(fileTree(layout.buildDirectory.dir("jacoco")) {
        include("test.exec", "integrationTest.exec", "acceptanceTest.exec")
    })
    classDirectories.setFrom(businessClasses)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.jacocoTestReport)
    executionData(fileTree(layout.buildDirectory.dir("jacoco")) {
        include("test.exec", "integrationTest.exec", "acceptanceTest.exec")
    })
    classDirectories.setFrom(businessClasses)
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = "0.85".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

tasks.register<JavaExec>("demoRun") {
    group = "application"
    description = "Start a disposable localhost pantry with PostgreSQL and signed demo tokens (requires Docker)."
    classpath = demo.runtimeClasspath
    mainClass.set("com.givemeameal.demo.PantryDemo")
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(21))
    })
    standardInput = System.`in`
}
