# 构建指南（v2.2.0）

## 1. 环境要求

- **JDK 21**（推荐 GraalVM JDK 21 / Temurin JDK 21）
- **Gradle**：项目自带 Gradle Wrapper（`gradlew` / `gradlew.bat`，Gradle 8.14.2，含 SHA-256 校验），亦兼容本地 Gradle 8.8+。
- 构建插件：`net.neoforged.moddev` `2.0.149`，目标 NeoForge `21.1.215` / Minecraft `1.21.1`。

## 2. 构建命令

```bash
# Windows
.\gradlew.bat clean build

# Linux / macOS
./gradlew clean build
```

若本机 Gradle 缓存已就绪，可追加 `--offline --no-daemon` 实现完全离线构建。

- 构建产物：`build/libs/createtrain_optimization-2.2.0-1.21.1.jar`
- 源码包与校验文件通过 GitHub Releases 随版本一并发布，仓库本身不提交编译后的二进制 JAR。
