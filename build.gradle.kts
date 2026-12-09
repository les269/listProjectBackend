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
     // 與 ListProjectBackendApplication.main 固定的時區一致，測試結果不受機器時區影響
     systemProperty("user.timezone", "Asia/Taipei")
 }

 tasks.withType<JavaCompile>() {
     options.encoding = "UTF-8"
 }

 tasks.withType<Javadoc>() {
     options.encoding = "UTF-8"
 }


// 手動部署：.\gradlew.bat deploy
// 部署目錄由工作排程器在使用者登入時以 javaw -jar 啟動（scripts/register-logon-task.ps1 註冊），
// 不用 Windows 服務：服務在 Session 0，/api/open-file 開的 explorer 視窗使用者看不到。
// 流程：test + bootJar 成功 → 結束工作 → 複製 JAR → 執行工作；測試或打包失敗不會停止後端。
// build / bootJar 不會觸發部署，避免更新半成品。
val deployDir = "C:/code/listProjectBackend-tomcat"
val deployTaskName = "listProjectBackend"

tasks.register<Exec>("stopServiceForDeploy") {
    group = "deployment"
    description = "結束後端排程工作"
    dependsOn("test", "bootJar")
    commandLine("schtasks", "/end", "/tn", deployTaskName)
    // 工作原本就沒在執行時不視為失敗
    isIgnoreExitValue = true
    onlyIf { System.getProperty("os.name").startsWith("Windows", ignoreCase = true) }
    // 先複製成區域變數：doLast 直接引用 script 層級的 val 會抓住 script 物件，configuration cache 無法序列化
    val taskName = deployTaskName
    doLast {
        // schtasks /end 不等程序完全結束，等工作離開 Running 狀態（JAR 解除鎖定）再複製
        val deadline = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < deadline) {
            // State 是列舉名稱，不受系統語系影響（schtasks /query 的狀態文字會被翻譯）
            val query = ProcessBuilder(
                "powershell", "-NoProfile", "-Command",
                "(Get-ScheduledTask -TaskName '$taskName').State"
            ).redirectErrorStream(true).start()
            val state = query.inputStream.bufferedReader().readText().trim()
            query.waitFor()
            if (state != "Running") break
            Thread.sleep(500)
        }
    }
}

tasks.register<Exec>("startServiceAfterDeploy") {
    group = "deployment"
    description = "執行後端排程工作"
    commandLine("schtasks", "/run", "/tn", deployTaskName)
    onlyIf { System.getProperty("os.name").startsWith("Windows", ignoreCase = true) }
}

tasks.register<Copy>("deploy") {
    group = "deployment"
    description = "測試通過後結束後端、複製 JAR 到部署目錄並重新啟動"
    dependsOn("stopServiceForDeploy")
    from(tasks.bootJar.flatMap { it.archiveFile })
    into(deployDir)
    finalizedBy("startServiceAfterDeploy")
}
