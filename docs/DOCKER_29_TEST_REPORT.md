# Проверка Testcontainers на Docker 29 в PR #1

На коммите `994e8b4` все 14 SQL-классов завершились с `initializationError`.
В [артефакте CI](https://github.com/Fen0nim/Dextur-Reputation/actions/runs/51503199839/artifacts/17735116071)
первый ответ Docker содержит HTTP 400 для API 1.32 при минимуме 1.40.
[Причина и повторная проверка](BUILDING.md#docker-29-и-проверка-sql).

В storage обновлены три прямые и три транзитивные тестовые зависимости Testcontainers
с 1.21.3 до 1.21.4. Для всех шести модулей SHA-256 файлов POM, JAR и sources JAR
сверены с опубликованными в Maven Central суммами. STRICT locks сохранены.

На Linux с Java 25 и Gradle 9.7.0 задача `verifyIdeaSources` со строгой проверкой
завершилась успешно. Проверено 113 архивов, включая все шесть модулей Testcontainers.
У пустого артефакта Guava `listenablefuture:9999.0-empty-to-avoid-conflict-with-guava`
исходники не опубликованы.

Регрессия запуска проверена на Docker Engine 29.9.2 с минимальным API 1.40.
В локальном `clean releaseCheck --no-build-cache` оба класса, ранее падавшие до запуска тестов,
выполнили по 33 сценария `equivalentContracts` на реальных MariaDB и MySQL без ошибок.
В локальном `ReleaseAdminTest` проверка снимка и отказ при активном писателе прошли на JSON и SQLite.

Результаты для конкретной ревизии доступны в [проверках PR #1](https://github.com/Fen0nim/Dextur-Reputation/pull/1/checks).
Для принятия исправления нужны обычные сборки на Linux, Windows и macOS и полный
`releaseCheck` с MariaDB 11.4.8 и MySQL 8.4.7. Обычная сборка покрывает JSON и SQLite.
