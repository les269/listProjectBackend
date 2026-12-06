plugins {
    java
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.spring") version "2.4.21"
    id("org.springframework.boot") version "4.1.1"
    id("io.spring.dependency-management") version "1.1.7"
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(libs.com.microsoft.playwright)
    implementation(libs.org.springdoc.openapi.starter.webmvc.ui)
    implementation(libs.org.springframework.boot.spring.boot.starter.web)
    implementation(libs.org.springframework.boot.spring.boot.starter.jdbc)
    implementation(libs.org.springframework.boot.spring.boot.starter.data.jpa)
    implementation(libs.org.springframework.spring.expression)
    implementation(libs.org.xerial.sqlite.jdbc)
    implementation(libs.org.postgresql.postgresql)
    // Source: https://mvnrepository.com/artifact/org.mapstruct/mapstruct
    implementation(libs.org.mapstruct.mapstruct)
    implementation(libs.org.hibernate.orm.hibernate.community.dialects)
    // Source: https://mvnrepository.com/artifact/org.jsoup/jsoup
    implementation(libs.org.jsoup.jsoup)
    implementation(libs.net.java.dev.jna.jna.platform)
    implementation(libs.com.google.guava.guava)
    implementation(libs.com.jayway.jsonpath.json.path)
    // Source: https://mvnrepository.com/artifact/org.eclipse.yasson/yasson
    implementation(libs.org.eclipse.yasson.yasson)
    // Source: https://mvnrepository.com/artifact/com.github.houbb/opencc4j
    implementation(libs.com.github.houbb.opencc4j)
    // Source: https://mvnrepository.com/artifact/org.apache.fesod/fesod-sheet
    implementation(libs.org.apache.fesod.fesod.sheet)

    compileOnly(libs.org.projectlombok.lombok)
    
    annotationProcessor(libs.org.projectlombok.lombok)
    annotationProcessor(libs.org.mapstruct.mapstruct.processor)
    annotationProcessor(libs.org.projectlombok.lombok.mapstruct.binding)
    
    testImplementation(libs.org.springframework.boot.spring.boot.starter.test)
}

tasks.register<JavaExec>("installPlaywrightChromium") {
    group = "playwright"
    description = "Install the Chromium version bundled with Playwright"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.microsoft.playwright.CLI")
    args("install", "chromium")
}

group = "com.lsb"
version = "0.0.1-SNAPSHOT"
description = "listProjectBackend"

springBoot {
    mainClass.set("com.lsb.listProjectBackend.ListProjectBackendApplication")
}


 tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
     archiveFileName.set("${project.name}.jar")
 }


 tasks.withType<Test> {
     useJUnitPlatform()
 }

 tasks.withType<JavaCompile>() {
     options.encoding = "UTF-8"
 }

 tasks.withType<Javadoc>() {
     options.encoding = "UTF-8"
 }


// 手動部署：.\gradlew.bat deploy
// 部署目錄是 WinSW 包裝的 Windows 服務（java -jar 執行），不是外部 Tomcat，換檔前必須先停服務。
// 流程：test + bootJar 成功 → 停服務 → 複製 JAR → 啟服務；測試或打包失敗不會停服務。
// build / bootJar 不會觸發部署，避免更新半成品。
val deployDir = "C:/code/listProjectBackend-tomcat"
val serviceExePath = "$deployDir/listProjectBackend-service.exe"

tasks.register<Exec>("stopServiceForDeploy") {
    group = "deployment"
    description = "停止 Windows 服務"
    dependsOn("test", "bootJar")
    commandLine(serviceExePath, "stop")
    // 服務原本就停止時 stop 會回傳非 0，不視為失敗
    isIgnoreExitValue = true
    onlyIf { System.getProperty("os.name").startsWith("Windows", ignoreCase = true) }
}

tasks.register<Exec>("startServiceAfterDeploy") {
    group = "deployment"
    description = "啟動 Windows 服務"
    commandLine(serviceExePath, "start")
    onlyIf { System.getProperty("os.name").startsWith("Windows", ignoreCase = true) }
}

tasks.register<Copy>("deploy") {
    group = "deployment"
    description = "測試通過後停止服務、複製 JAR 到部署目錄並重新啟動服務"
    dependsOn("stopServiceForDeploy")
    from(tasks.bootJar.flatMap { it.archiveFile })
    into(deployDir)
    finalizedBy("startServiceAfterDeploy")
}
