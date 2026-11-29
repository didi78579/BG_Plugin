plugins {
    java
}

group = "com.mcroyale"
version = "0.1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://mvn.lumine.io/repository/maven-public/") // ModelEngine
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.2.build.135-stable")
    compileOnly("com.ticxo.modelengine:ModelEngine:R4.1.1") // 3인칭 모션 (선택)
}

// Java 25 이상 JDK로 빌드 (Paper 26.x 요구사항)
tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}
