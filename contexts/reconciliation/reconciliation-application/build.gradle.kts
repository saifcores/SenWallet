plugins {
    id("senwallet.java-library")
}

dependencies {
    api(project(":contexts:reconciliation:reconciliation-domain"))
    implementation(platform(libs.spring.boot.bom))
    implementation(libs.spring.tx)
}
