plugins {
    id("senwallet.java-library")
}

dependencies {
    api(project(":contexts:reconciliation:reconciliation-application"))
    implementation(project(":platform:ledger-client"))
    implementation(project(":platform:event-contracts"))
    implementation(platform(libs.spring.boot.bom))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.amqp)
    implementation(libs.aws.s3)
    runtimeOnly(libs.postgresql)
}
