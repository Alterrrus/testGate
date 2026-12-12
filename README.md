# testGate

Сервис-интегратор на Spring Boot, который принимает JSON по REST, обрабатывает его
процедурой в PostgreSQL, затем по расписанию забирает результаты из второй процедуры,
отправляет их наружу через Feign и подтверждает доставку третьей процедурой. Если доставка
не удалась после всех повторов, уходит уведомление на почту. Счётчики попыток доставки
хранятся в той же базе, поэтому рестарт приложения не приводит к повторным попыткам.

## Стек

| Компонент | Версия |
|---|---|
| Spring Boot | **4.2.0** (последний стабильный GA) |
| Java | **25 (LTS)** |
| Gradle | 9.9.3 (wrapper, Groovy DSL) |
| Spring Cloud | 2026.0.0 (OpenFeign) |
| БД | PostgreSQL (JDBC) — процедуры и реестр попыток в базе `testgate` |
| Миграции | Liquibase 5.x (`spring-boot-starter-liquibase`) |
| Почта | Spring Mail API (`JavaMailSender`) |

> Официальной «LTS-линейки» у Spring Boot нет: поддержка каждого минорного релиза длится
> 13 месяцев. Поэтому взят последний стабильный релиз — 4.2.0, а LTS-компонент здесь — Java 25.

## Как это работает

```mermaid
flowchart LR
    C[Клиент] -->|POST /api/v1/requests JSON| R[RestCotroller1]
    R -->|202 Accepted + X-Request-Id| C
    R --> Q[[Очередь procedure1]]
    Q --> W[Пул потоков procedure1<br/>таймаут на поток]
    W -->|JDBC call| P1[(procedure1)]
    S[Планировщик<br/>каждые 5 с] -->|batch| P2[(procedure2)]
    P2 --> L[Пул потоков listener]
    L -->|счётчик попыток| PG[(PostgreSQL<br/>реестр попыток)]
    L -->|Feign POST /api/v1/results| E[Внешняя система]
    E -->|2xx| P3[(procedure3 — подтверждение)]
    L -->|ошибка, до 5 попыток| M[Почта ops@example.com]
```

1. **Приём запроса.** `RestCotroller1` принимает тело `application/json`, отдаёт
   `202 Accepted` и `X-Request-Id` (из заголовка запроса или сгенерированный UUID).
   Тело передаётся в procedure1 дословно, без разбора структуры.
2. **procedure1 многопоточно.** `Procedure1Service` ставит задачу в пул
   (`testgate.procedure1.thread-count`, по умолчанию 8 потоков, очередь 256). На каждый
   вызов заводится watchdog: если процедура не уложилась в `timeout-ms` (5 с), рабочий поток
   прерывается, в лог пишется `ERROR procedure1 exceeded the ... timeout`, а у самой JDBC-команды
   дополнительно выставлен `setQueryTimeout` — так вызов обрывается и на стороне PostgreSQL.
   При переполнении очереди запрос получает `503` (backpressure).
3. **Опрос procedure2 многопоточно.** `@Scheduled(fixedDelay = 5 с)` вызывает procedure2
   (`batch-size` = 100). Каждая полученная строка уходит в пул listener (4 потока), поэтому
   медленная доставка одной строки не задерживает остальные. Повторный запуск опроса, пока
   предыдущий ещё выполняется, пропускается; одна и та же строка не обрабатывается дважды
   (набор in-flight).
4. **Доставка через Feign.** `ResultSenderClient` делает `POST /api/v1/results` с телом
   `{id, requestId, payload}`. При `2xx` вызывается procedure3 с `id` — подтверждение
   прочтения результата.
5. **Retry и почта.** Ошибка отправки (или ошибка procedure3) повторяется с растущей паузой
   (2 с, 4 с, 8 с… не более 30 с). Всего `max-attempts` попыток (по умолчанию 5). Каждая
   попытка сначала регистрируется в PostgreSQL. После исчерпания `FailureMailNotifier`
   отправляет письмо через mail API, а строка помечается `EXHAUSTED`; повторные опросы —
   в том числе после рестарта — её пропускают и писем больше не шлют.

## Структура

| Пакет | Назначение |
|---|---|
| `api` | `RestCotroller1`, DTO ответа, обработчик ошибок |
| `service` | `Procedure1Service` (пул + таймауты), `Procedure2Poller`, `ResultDeliveryService` |
| `dao` | JDBC-вызовы трёх процедур (`ProcedureDao` / `JdbcProcedureDao`) |
| `registry` | PostgreSQL-реестр попыток: `DeliveryAttemptStore`, `JdbcDeliveryAttemptStore` |
| `client` | Feign-клиент получателя и DTO результата |
| `notify` | письмо о недоставленном результате |
| `config` | свойства `testgate.*`, пулы потоков |

## API

```http
POST /api/v1/requests
Content-Type: application/json
X-Request-Id: order-42        (необязательно)

{"customer":"ACME","amount":42}
```

```http
HTTP/1.1 202 Accepted
X-Request-Id: order-42

{"requestId":"order-42","status":"ACCEPTED","acceptedAt":"2026-12-10T08:30:00Z"}
```

| Код | Когда |
|---|---|
| 202 | запрос принят и поставлен в очередь procedure1 |
| 400 | пустое тело или некорректный JSON |
| 503 | очередь procedure1 переполнена — повторите позже |

Служебные эндпоинты Actuator: `GET /actuator/health`, `/actuator/info`, `/actuator/metrics`.

## Контракт БД

Схема и процедуры создаются Liquibase-чейнджлогом
([003-create-testgate-procedures.yaml](src/main/resources/db/changelog/changes/003-create-testgate-procedures.yaml)):

```sql
procedure1(p_request_id text, p_payload text) returns void
procedure2(p_batch_size integer) returns table (id bigint, request_id text, payload text)
procedure3(p_id bigint) returns void
```

Вызовы идут как `SELECT procedure1(?, ?)`, `SELECT id, request_id, payload FROM procedure2(?)`
и `SELECT procedure3(?)` — процедуры реализованы функциями PostgreSQL.

Имена процедур и таймаут JDBC настраиваются через `testgate.procedures.*`.

## Реестр попыток (PostgreSQL)

Всей схемой базы `testgate` управляет **Liquibase**: changelog применяется при старте.
Таблица реестра создаётся changeset-ом `001-create-testgate-delivery-attempt`
([db.changelog-master.yaml](src/main/resources/db/changelog/db.changelog-master.yaml)):

```sql
CREATE TABLE IF NOT EXISTS testgate_delivery_attempt (
    result_id  BIGINT PRIMARY KEY,
    attempts   INTEGER NOT NULL DEFAULT 0,
    status     VARCHAR(16) NOT NULL DEFAULT 'PENDING',   -- PENDING | EXHAUSTED
    last_error TEXT,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_testgate_delivery_attempt_status CHECK (status IN ('PENDING', 'EXHAUSTED'))
);
```

- Каждая попытка атомарно увеличивает `attempts`
  (`INSERT ... ON CONFLICT (result_id) DO UPDATE ... RETURNING attempts`), поэтому счётчик
  переживает рестарт и не зависит от состояния памяти.
- `EXHAUSTED` ставится условным `UPDATE ... WHERE status <> 'EXHAUSTED'`: письмо уходит
  ровно один раз, даже если приложение упало сразу после отправки.
- Отметка ставится **до** отправки письма, поэтому при падении между этими шагами письмо
  может не уйти — уведомления не дублируются (для гарантированной доставки письма нужен
  outbox-паттерн).
- Успешная доставка удаляет строку: следующий результат с тем же `id` начнёт с первой попытки.
- Счётчик увеличивается **до** попытки отправки: падение процесса во время вызова Feign
  расходует попытку, а не повторяет её бесконечно.
- Разросшиеся «отравленные» строки можно чистить вручную:
  `DELETE FROM testgate_delivery_attempt WHERE status = 'EXHAUSTED' AND updated_at < now() - interval '30 days';`

### Миграции

```
src/main/resources/db/changelog/
├── db.changelog-master.yaml                  # подключает changeset-файлы
└── changes/
    ├── 001-create-testgate-delivery-attempt.yaml
    ├── 002-create-testgate-result-table.yaml
    └── 003-create-testgate-procedures.yaml
```

- Liquibase 5.x подключается стартером `spring-boot-starter-liquibase`; путь к мастер-чейнджлогу
  задан в `spring.liquibase.change-log`.
- Служебные таблицы `databasechangelog` / `databasechangeloglock` создаются в том же
  PostgreSQL-схеме (`public`).
- Создание таблиц защищено предусловием `not: tableExists` + `onFail: MARK_RAN`: если таблица
  уже существует (создана вручную или прошлой версией приложения), changeset помечается как
  выполненный и миграция не падает.
- Объекты, которые могли появиться раньше таблиц, создаются отдельными идемпотентными
  changeset-ами: CHECK-ограничение — через `DO $$ ... IF NOT EXISTS ...`, индекс — через
  `CREATE INDEX IF NOT EXISTS`. Так схема дозаполняется даже на «старой» базе.
- Процедуры создаются через `CREATE OR REPLACE FUNCTION`, поэтому повторный запуск для них
  тоже безопасен.
- Новая миграция: добавить файл `changes/004-....yaml` и `include` на него в мастер-чейнджлог;
  id changeset-а менять нельзя — Liquibase считает его идентификатором применённой миграции.
- Откат последней миграции: `liquibase rollback-count --count=1` (у changeset-ов заданы
  `rollback`: удаление функции/таблицы).
- При недоступном PostgreSQL миграция не применяется, и приложение не стартует (fail-fast).

## Конфигурация

Все параметры лежат в [application.yml](src/main/resources/application.yml) и переопределяются
переменными окружения.

| Свойство | По умолчанию | Назначение |
|---|---|---|
| `testgate.procedure1.thread-count` | 8 | потоков, обрабатывающих procedure1 |
| `testgate.procedure1.queue-capacity` | 256 | очередь перед пулом (переполнение → 503) |
| `testgate.procedure1.timeout-ms` | 5000 | таймаут выполнения на поток |
| `testgate.listener.batch-size` | 100 | сколько строк забирать из procedure2 |
| `testgate.listener.thread-count` | 4 | потоков доставки результатов |
| `testgate.listener.poll-interval-ms` | 5000 | пауза между опросами procedure2 |
| `testgate.delivery.max-attempts` | 5 | всего попыток отправки (включая первую) |
| `testgate.delivery.backoff-ms` / `backoff-multiplier` / `max-backoff-ms` | 2000 / 2.0 / 30000 | паузы между попытками |
| `testgate.result-sender.url` | `http://localhost:8090` | адрес внешней системы (Feign) |
| `testgate.mail.enabled` / `from` / `to` | true / testgate@example.com / ops@example.com | почтовые уведомления |
| `spring.datasource.url` | `jdbc:postgresql://localhost:5432/testgate` | база `testgate` (процедуры и реестр) |
| `spring.datasource.username` / `password` | testgate / testgate | доступ к базе |
| `spring.liquibase.change-log` | `classpath:db/changelog/db.changelog-master.yaml` | мастер-чейнджлог схемы |
| `spring.liquibase.enabled` | true | выполнять миграции при старте |
| `PG_HOST`, `PG_PORT`, `PG_DB`, `PG_USERNAME`, `PG_PASSWORD` | localhost / 5432 / testgate / testgate / testgate | подключение к PostgreSQL |
| `MAIL_HOST`, `MAIL_PORT` | localhost / 1025 | SMTP |

## Локальный запуск

Требуются JDK 25 (или 21 — тогда поменяйте `java.toolchain` в build.gradle) и Docker.

```bash
# 1. PostgreSQL + Mailpit (SMTP-заглушка, письма видны на http://localhost:8025)
docker compose up -d

# 2. Приложение: Liquibase сам создаст таблицы и процедуры
./gradlew bootRun

# 3. Проверка
curl -i -X POST http://localhost:8080/api/v1/requests \
    -H 'Content-Type: application/json' -H 'X-Request-Id: order-42' \
    -d '{"customer":"ACME","amount":42}'
```

Схему базы `testgate` (таблицы и процедуры) приложение создаёт само при старте через
Liquibase (пользователю БД нужны права на создание объектов). Если PostgreSQL недоступен,
приложение не стартует (fail-fast) — без реестра нельзя гарантировать отсутствие повторных
попыток.

Внешняя система-получатель (`testgate.result-sender.url`) должна принимать
`POST /api/v1/results` с телом `{"id":1,"requestId":"order-42","payload":"{...}"}`.
Если её нет, доставка будет ретраиться, а после 5 попыток письмо прилетит в Mailpit.

## Сборка и тесты

```bash
./gradlew build     # компиляция + тесты + bootJar
./gradlew test      # только тесты
java -jar build/libs/testGate-0.0.1-SNAPSHOT.jar
```

Покрыто тестами: приём/валидация запроса, отправка в procedure1, прерывание по таймауту с
записью ошибки в лог, опрос procedure2 и параллельная обработка, успешная доставка с
подтверждением, ретраи до исчерпания попыток, продолжение счёта после «рестарта»,
однократное письмо, содержимое письма.

Интеграционные тесты применяют настоящий Liquibase-чейнджлог к PostgreSQL: проверяются
запись changeset-а `001-create-testgate-delivery-attempt` в `databasechangelog`, работа реестра
попыток и вызовы всех трёх процедур (`procedure1` → строка в `testgate_result` →
`procedure2` → `procedure3` помечает прочитанной). Отдельный тест
`LiquibasePreconditionsTest` готовит базу с уже существующими таблицами и проверяет, что
создание таблиц помечается `MARK_RAN`, а ограничение, индекс и процедуры всё равно создаются
и повторный прогон ничего не меняет.

Интеграционные тесты запускаются только при заданном PostgreSQL:

```bash
TESTGATE_TEST_PG_URL=jdbc:postgresql://localhost:5432/testgate \
TESTGATE_TEST_PG_USER=testgate TESTGATE_TEST_PG_PASSWORD=testgate \
./gradlew test --tests '*Jdbc*Test'
```

## Проектные замечания

- **Класс назван `RestCotroller1`** — как в постановке (опечатка сохранена); при желании
  переименуйте.
- **Реестр попыток — в PostgreSQL.** Рестарт не сбрасывает счётчики и не порождает повторных
  писем. Гарантия доставки при этом «как минимум один раз»: если процесс упадёт после
  успешного `POST` к получателю, но до подтверждения в procedure3, результат будет отправлен
  повторно (идемпотентность на стороне получателя — его ответственность).
- **procedure3 вызывается только при успехе**, поэтому «отравленная» строка остаётся в
  procedure2 навсегда. Её нужно разбирать вручную либо добавить в procedure2 статус/лимит
  попыток — сервис такие строки пропускает без повторных писем и без новых попыток,
  пока существует запись `EXHAUSTED` в PostgreSQL.
- **Таймаут procedure1 двойной**: watchdog прерывает поток, `setQueryTimeout` обрывает запрос
  в PostgreSQL. JDBC-драйвер не всегда реагирует на interrupt, поэтому оба механизма важны.
- **Пейлоад не парсится** — сервис выступает транспортом, схема JSON принадлежит procedure1.
