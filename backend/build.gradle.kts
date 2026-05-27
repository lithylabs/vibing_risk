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
    implementation(libs.aws.sdk.dynamodb)
    implementation(libs.aws.sdk.url.connection.client)
    implementation(libs.joda.time)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.simple)
    implementation(projects.shared)
    testImplementation(libs.kotlin.testJunit)
}

tasks.shadowJar {
    archiveFileName.set("backend-all.jar")
}

val lambdaBundle by tasks.registering(Sync::class) {
    dependsOn(tasks.shadowJar)
    into(layout.buildDirectory.dir("lambda"))
    from(tasks.shadowJar) {
        into("lib")
    }
}

tasks.register<Exec>("samLocalStartApi") {
    dependsOn(lambdaBundle)
    workingDir = projectDir
    standardOutput = System.out
    errorOutput = System.err
    commandLine(
        "sam",
        "local",
        "start-api"
    )
}
