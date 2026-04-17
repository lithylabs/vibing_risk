plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.shadow)
}

group = "com.lithylabs.allies"
version = "1.0.0"

dependencies {
    implementation(libs.aws.lambda.java.core)
    implementation(libs.aws.lambda.java.events)
    implementation(libs.kotlinx.serialization.json)
    implementation(projects.shared)
    testImplementation(libs.kotlin.testJunit)
}

tasks.shadowJar {
    archiveFileName.set("backend-all.jar")
}

tasks.register<Exec>("samLocalStartApi") {
    dependsOn(tasks.shadowJar)
    workingDir = projectDir
    commandLine(
        "sam",
        "local",
        "start-api",
        "--template-file",
        "template.yaml",
        "--warm-containers",
        "eager",
    )
}
