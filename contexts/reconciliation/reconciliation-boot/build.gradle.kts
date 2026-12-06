plugins {
    id("senwallet.spring-service")
    id("senwallet.integration-test")
}

dependencies {
    implementation(project(":contexts:reconciliation:reconciliation-infrastructure"))
    implementation(project(":platform:ledger-client"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.amqp)
    implementation(libs.spring.boot.starter.oauth2.resource.server)
    implementation(libs.spring.boot.starter.oauth2.client)
    implementation(libs.flyway.database.postgresql)
    runtimeOnly(libs.postgresql)

    integrationTestImplementation(project(":contexts:ledger:ledger-boot"))
    integrationTestImplementation(project(":contexts:payments:payments-boot"))
    integrationTestImplementation(project(":simulators:bank"))
    integrationTestImplementation(project(":simulators:mno"))
    integrationTestImplementation(project(":platform:test-support"))
    integrationTestImplementation(platform(libs.testcontainers.bom))
    integrationTestImplementation(libs.testcontainers.junit.jupiter)
    integrationTestImplementation(libs.spring.boot.starter.webmvc.test)
    integrationTestImplementation(libs.swagger.parser)
}

tasks.bootJar {
    archiveFileName = "reconciliation.jar"
}
