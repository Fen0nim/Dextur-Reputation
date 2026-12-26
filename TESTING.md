# Приёмка Reputation с Core

Стенд изолированный, JDK 25, Paper 26.2 build 135. Build 134 не входит в заявленную совместимость этой ветки. Сборка API и автоматическая проверка SHA описаны в [BUILDING](docs/BUILDING.md). Перед проверкой соберите [Core 992da9a](https://github.com/Fen0nim/DexturCore/tree/992da9aab52534bc1f1bbe952fac107b57a764b0) согласно его TESTING.md. Независимо соберите предыдущий Reputation 1e3b00f через `:reputation-paper:shadowJar` в отдельной копии.

## Сборка и данные

```sh
./gradlew -I scripts/verify-idea-sources.init.gradle verifyIdeaSources --no-configuration-cache --dependency-verification strict
./gradlew clean build :reputation-paper:runtimeProbeJar --no-build-cache
./gradlew releaseCheck --no-build-cache --rerun-tasks
python3 scripts/audit-release.py --baseline-jar "$OLD"
```

Проверить XML с нулём ошибок, отказов и пропусков. Обычный build проверяет JSON и файловую SQLite. Для releaseCheck нужен Docker с MySQL 8.4.7 и MariaDB 11.4.8. При неработающем Docker SQL остаётся непроверенным. Повторить упаковку и сравнить SHA-256 обоих JAR согласно CI. В production JAR запрещены классы Core и QA. Все прежние API-классы сравниваются побайтно.

## Paper отдельно

Укажите абсолютные пути PAPER, MOJANG, OLD, CORE и PROBE к Paper 135, Mojang 26.2, предыдущему DexturReputation.jar, DexturCore-1.0.0.jar и CoreProbe-1.0.0.jar. Для повторного запуска можно передать --paper-cache "$SOLO" из проверенного прогона Paper, чтобы использовать уже подготовленные libraries и versions. Переменная QA указывает на каталог вне репозитория. Только с принятым EULA и на локальном изолированном стенде:

```sh
python3 scripts/core-matrix.py --accept-eula --paper "$PAPER" --mojang "$MOJANG" --core "$CORE" --probe "$PROBE" --old "$OLD" --libraries "$SOLO/libraries" --output "$QA/matrix"
python3 scripts/paper-smoke.py --accept-eula --paper-jar "$PAPER" --mojang-cache "$MOJANG" --core-jar "$CORE" --directory "$QA/json" --storage-type JSON --voting
python3 scripts/paper-smoke.py --accept-eula --paper-jar "$PAPER" --mojang-cache "$MOJANG" --core-jar "$CORE" --directory "$QA/sqlite" --storage-type SQLITE
```

Для серверных SQL-проверок повторите второй запуск без --voting с новым каталогом, --storage-type MYSQL и явно --database-engine MYSQL или MARIADB. Для остальных smoke-скриптов Paper тоже требуется --core-jar. Отдельно запустите solo из Core TESTING.md. Проверяйте ноль объявлений прежнего JAR, ровно одно после готовности нового, правильный контракт и нативные API, сохранение профилей после рестарта, снятие объявления и сервисов при остановке. Обязательны отсутствие Core, несовместимость версии, отзыв и дубли, поздний старт/отказ хранилища, отсутствие соседей и RU/EN. Проверки прежней версии не подтверждают совместимость новой.

## Откат

На остановленном сервере сохраните данные, журналы, настройки и обе сборки. Верните проверенный предыдущий Reputation и совместимый Core с учётом зависимостей остальных модулей. Не сбрасывайте хранилище и не повторяйте принятые операции. Проверьте готовность и прежний нативный API. Этот этап не меняет схему данных.

SOLO указывает на каталог отдельного прогона Core solo с проверенным Paper. Для отрицательных сценариев скрипт компилирует во временном каталоге два изолированных варианта потребителя с помощью javac и библиотек этого прогона. Первый запрашивает CoreApi 2.0.0, второй намеренно дублирует публикацию. В обоих случаях используется неизменённый Core с проверенным SHA-256. Ожидается остановка Reputation без READY и остаточных объявлений. Временные JAR не используются за пределами теста.
