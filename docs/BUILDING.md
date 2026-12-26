# Сборка 1.0.1 на macOS, Windows и Linux

Используйте Java 25 и включённый Gradle Wrapper 9.7.0. Глобальная установка Gradle не нужна. В IntelliJ IDEA: Gradle distribution = Wrapper, Gradle JVM = Java 25; Project SDK также Java 25. Откройте корень проекта и выполните Gradle sync. Для обычной сборки Docker и настройка java.io.tmpdir не нужны.

## macOS / Linux

```sh
java -version
./gradlew --version
./gradlew clean build --no-build-cache
```

## Windows PowerShell

```powershell
java -version
.\gradlew.bat --version
.\gradlew.bat clean build --no-build-cache
```

Обычный build выполняет compilation, domain/application/Paper adapter tests, все локальные JSON/SQLite и release-hardening tests, dependency verification и упаковку. Он не запускает контейнерные MariaDB/MySQL tests. Это разделение задач, а не пропуск SQL-проверок в выпуске.

## Полная проверка выпуска

Для неё нужен работающий Docker с доступом к Linux containers. На macOS/Linux:

```sh
docker info
./gradlew releaseCheck --no-build-cache
```

На Windows: `docker info`, затем `.\gradlew.bat releaseCheck --no-build-cache`. `releaseCheck` зависит от обычного build и `:reputation-storage:integrationTest`; выполняются обе реальные SQL suites. Отсутствие Docker здесь приводит к ошибке, не к незаметному skip. CI выполняет normal build на Linux/macOS/Windows, SQL releaseCheck — отдельным Linux job.

## Только упаковка

```sh
./gradlew :reputation-paper:shadowJar
```

Windows: `.\gradlew.bat :reputation-paper:shadowJar`. Это основной shaded Paper JAR, а не неполный module JAR. Команда упаковки не заменяет тестирование перед выпуском.

Результат обычной сборки: `reputation-paper/build/libs/DexturReputation.jar`. Устанавливайте его вместе с DexturCore-1.0.0.jar в Paper `plugins`. `DexturReputation-StorageAdmin.jar` — отдельный offline CLI; QA probe не нужен для сборки или установки плагина.

## Диагностика

Реальный тест локального хранилища:

```sh
./gradlew :reputation-storage:test --tests 'org.dextur.reputation.storage.LocalStorageTest' --stacktrace --no-build-cache
```

В PowerShell используйте `.\gradlew.bat` с тем же фильтром. XML/HTML находятся в `reputation-storage/build/test-results/test` и `build/reports/tests/test`. Смотрите первую IOException и полный cause chain. Параметр `-Djava.io.tmpdir` только для Gradle JVM не гарантирует его передачу forked test JVM; 1.0.1 не требует такого обходного пути.

Dependency verification и STRICT locks включены. Не используйте `--dependency-verification off`, broad trust или удаление verification metadata. При неизвестном checksum сохраните отчёт, проверьте координаты/источник и точный файл. 1.0.1 дополняет конкретные недостающие checksums из холодного разрешения, не меняя версии зависимостей.

Статус реально выполненных ОС и файловые ограничения — [отчёт 1.0.1](1.0.1_PORTABILITY_TEST_REPORT.md). Наличие CI job само по себе не подтверждает его удалённое исполнение.

### Docker 29 и проверка SQL

Если `docker info` проходит, а SQL-классы падают в `DockerClientProviderStrategy`, скачайте
артефакт `release-sql` из GitHub Actions. В отчёте `reputation-storage/build/reports/tests/integrationTest/`
откройте Standard error первого упавшего класса. Там виден ответ Docker на запрос клиента.
В [запуске PR #1](https://github.com/Fen0nim/Dextur-Reputation/actions/runs/51503199839/job/159166524149)
Docker 29.4.2 отклонил API 1.32 с HTTP 400, поскольку требовал как минимум 1.40.
[Testcontainers 1.21.4](https://github.com/testcontainers/testcontainers-java/releases/tag/1.21.4)
по умолчанию сначала [проверяет API 1.44](https://github.com/testcontainers/testcontainers-java/blob/1.21.4/core/src/main/java/org/testcontainers/dockerclient/DockerClientProviderStrategy.java#L412-L422).
Версия закреплена в тестовых зависимостях storage. Для проверки выполните
`./gradlew clean releaseCheck --no-build-cache` и проверьте результаты обеих СУБД.

[Отчёт о проверке Testcontainers на Docker 29](DOCKER_29_TEST_REPORT.md)

## Обязательный Core в рабочей ветке

В репозитории сохранён исходный артефакт `reputation-paper/libs/dexturcore-api-1.0.0.jar` из [DexturCore 992da9a](https://github.com/Fen0nim/DexturCore/tree/992da9aab52534bc1f1bbe952fac107b57a764b0). Он доступен в обычном checkout и в CI без второго токена. Воспроизведение в чистой копии указанного Core на JDK 25 — `./gradlew :api:jar`, затем сравнить `api/build/libs/dexturcore-api-1.0.0.jar` с локальным файлом побайтно. Контрольная сумма SHA-256 — `50e5ff58118bf5abcd7bcb6b3b95ebea285940c21f23ff2209da2b283ae1cddb`. Задача `:reputation-paper:verifyCoreApi` проверяет её перед компиляцией. Используется compileOnly и отдельный тестовый classpath. Не загружать этот файл в plugins, Maven или дистрибутив. На сервере API поставляет только DexturCore.
