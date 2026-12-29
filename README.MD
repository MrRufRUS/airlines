# Airlines

Учебный REST API для управления авиарейсами и бронированиями авиабилетов, разработанный на **Java 25, Spring Boot 4.x и Gradle**.

## Тема проекта

Система управления авиарейсами, пользователями и бронированиями авиабилетов.

## Сущности

### User — пользователь

| Поле | Тип Java | Тип SQL | Описание |
|---|---|---|---|
| id | Long | BIGINT | Первичный ключ |
| fullName | String | VARCHAR(255) | ФИО пользователя |
| email | String | VARCHAR(255) | Уникальный email |
| passwordHash | String | VARCHAR(255) | Хеш пароля |
| role | UserRole | ENUM | PASSENGER / ADMIN |

### Flight — рейс

| Поле | Тип Java | Тип SQL | Описание |
|---|---|---|---|
| id | Long | BIGINT | Первичный ключ |
| flightNumber | String | VARCHAR(10) | Номер рейса |
| departureIcao | String | CHAR(4) | ICAO аэропорта вылета |
| arrivalIcao | String | CHAR(4) | ICAO аэропорта прибытия |
| departureTime | Instant | TIMESTAMPTZ | Дата и время вылета (UTC) |
| arrivalTime | Instant | TIMESTAMPTZ | Дата и время прибытия (UTC) |
| capacity | Integer | INTEGER | Количество мест |

### Booking — бронирование

| Поле | Тип Java | Тип SQL | Описание |
|---|---|---|---|
| id | Long | BIGINT | Первичный ключ |
| userId | Long | BIGINT | FK → User |
| flightId | Long | BIGINT | FK → Flight |
| seatNumber | String | VARCHAR(5) | Номер места |
| serviceClass | ServiceClass | ENUM | Класс обслуживания |
| price | BigDecimal | DECIMAL(10,2) | Стоимость билета |
| status | BookingStatus | ENUM | Статус бронирования |
| bookedAt | Instant | TIMESTAMPTZ | Дата бронирования (UTC) |

**Классы обслуживания:** `ECONOMY`, `BUSINESS`, `FIRST`.

**Статусы бронирования:** `PENDING`, `CONFIRMED`, `CANCELLED`.

Стоимость билета хранится в `Booking`, поскольку зависит от класса обслуживания и условий покупки на момент бронирования.

### Связи между сущностями

- **User → Booking (1:N)** — пользователь может иметь несколько бронирований.
- **Flight → Booking (1:N)** — на один рейс может быть оформлено несколько бронирований.
- **User ↔ Flight (M:N)** — связь реализована через `Booking`.

PostgreSQL хранит данные и генерирует идентификаторы. Flyway создаёт схему, добавляет демонстрационные данные и заполняет счётчики бронирований миграциями из `src/main/resources/db/migration`.

## Запуск проекта

Для запуска приложения в контейнерах нужен Docker с Compose. Для локального запуска и тестов нужен JDK 25. На Windows с Docker в WSL выполняйте команды Docker и Gradle из терминала того же дистрибутива WSL.

### Приложение, PostgreSQL, Redis и Kafka через Compose

Создайте в корне проекта локальный файл `.env`.

```dotenv
DB_PASSWORD=замените_своим_паролем
DB_PORT=5433
JWT_SECRET=замените_случайным_секретом
```

Сгенерируйте секрет JWT командой `openssl rand -hex 32` и подставьте вывод в `JWT_SECRET`. Файл `.env` исключён из Git и контекста сборки Docker. Для входа используйте email и пароль зарегистрированного пользователя.

```bash
docker compose up --build -d
docker compose ps
curl -fsS http://127.0.0.1:8080/actuator/health
```

Compose дожидается готовности PostgreSQL, Redis и Kafka и запускает приложение с профилем `prod`. В сети Compose используются `postgres:5432`, `redis:6379` и `kafka:19092`. С хоста доступны PostgreSQL на порту `DB_PORT`, Redis на `6379` и Kafka на `localhost:9092`. Один брокер Apache Kafka 4.1.0 работает в режиме KRaft и хранит данные в томе `kafkadata`.

[Swagger UI](http://127.0.0.1:8080/docs) открывается без авторизации. Для защищённых запросов нажмите **Authorize** и введите JWT, полученный при входе. Actuator публикует `health`, `info` и `metrics`. При доступных PostgreSQL и Redis `/actuator/health` показывает `UP`. Для `info` и `metrics` используйте заголовок `Authorization: Bearer <JWT>`.

### Локальный запуск с профилем dev

Запустите зависимости через `docker compose up -d --wait postgres redis kafka`. Если уже запущен контейнер приложения, сначала выполните `docker compose stop app`, чтобы освободить порт 8080. В IntelliJ IDEA укажите `dev` в поле **Active profiles** и корень проекта как рабочую директорию. Из Linux, macOS или WSL запустите приложение так:

```bash
SPRING_PROFILES_ACTIVE=dev ./gradlew bootRun
```

В Windows PowerShell используйте:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
.\gradlew.bat bootRun
```

Профиль `dev` подключается к `localhost:5433` и `localhost:6379` по умолчанию, включает SQL-логирование и использует учебный JWT-секрет. В `prod` параметры подключения и JWT-секрет приходят из окружения, а бронирование закрывается за 30 минут до вылета. JWT действует один час в обоих профилях.

### Тесты и сборка

Запускайте из корня проекта с JDK 25. Для интеграционных тестов и полной сборки Docker должен быть доступен из того же терминала. Testcontainers создаёт отдельные PostgreSQL 17, Redis 7 и Kafka 4.1.0. Flyway подготавливает схему автоматически. В профиле `test` класс `AirlinesApplicationTests` проверяет покупку, откат, доставку уведомлений, повторную обработку события и DLT. Тесты конкурентности используют PostgreSQL и Redis с отключённой отправкой в Kafka.

```bash
./gradlew test --tests '*ServiceTest'
./gradlew test --tests '*FlightSecurityTest'
./gradlew test --tests '*AirlinesApplicationTests'
./gradlew build
```

GitHub Actions запускает полную сборку с JDK 25 на Linux при push и pull request в `master` или `main`.

### Проверка REST API

Получить список рейсов:

```http
GET http://localhost:8080/api/v1/flights?page=0&size=10&sort=departureTime,asc
```

Получить рейс по идентификатору:

```http
GET http://localhost:8080/api/v1/flights/1
```

Flyway заполняет пустую базу один раз. После перезапуска приложения данные сохраняются в томе `pgdata`.

Списки рейсов, пользователей и бронирований возвращают объект с полями `content`, `page`, `size` и `total`. Первая страница имеет номер 0. Размер страницы по умолчанию — 20, максимум — 100. `total` — количество записей во всей выборке.

### Проверка блокировки при бронировании

Авторизуйтесь в Swagger токеном пассажира. Чтобы наблюдать SQL-запросы, используйте профиль `dev`.

1. В Swagger найдите ID будущего рейса со свободными местами.
2. Откройте сеанс PostgreSQL командой `docker compose exec postgres psql -U app -d app`. На локальной базе выполните команды ниже, заменив `1` на ID выбранного рейса.

   ```sql
   BEGIN;
   UPDATE flights SET version = version + 1 WHERE id = 1;
   ```

3. Оставив транзакцию открытой, отправьте из Swagger `POST /api/v1/me/bookings` для того же рейса с новым UUID в `Idempotency-Key`. Передайте ID рейса, свободное место `12A`, класс `ECONOMY` и цену `12000`. Запрос дождётся освобождения строки рейса.
4. Выполните `COMMIT;` в сеансе PostgreSQL. При наличии места запрос завершится с `201 Created`. Убедитесь, что счётчик вырос на единицу, запросом `SELECT booked_seats FROM flights WHERE id = 1;`.

## ЛР6 — события бронирования и уведомления

После создания брони сервис сохраняет событие `BookingPurchased` с полями `eventId`, `bookingId`, `flightId`, `buyerEmail` и `occurredAt`. Оба маршрута создания используют один `BookingService`. Повтор успешного запроса с прежним ключом идемпотентности возвращает сохранённый ответ без новой записи в `outbox`.

```mermaid
flowchart LR
    A[POST бронирования] --> B[Транзакция PostgreSQL]
    B --> C[Бронь, счётчик мест и outbox]
    C -->|COMMIT| D[OutboxPublisher]
    D -->|Ключ flightId| E[booking-events]
    E --> F[Группа notifications]
    F --> G[Таблица notifications]
    F -->|Три неудачные попытки| H[booking-events.DLT]
    G --> I[GET /api/v1/me/notifications]
```

Миграция V6 создаёт таблицы `outbox` и `notifications`. При откате покупки запись события тоже откатывается. После коммита отдельная задача каждые 500 мс ищет готовые события. Один SQL-запрос с `FOR UPDATE SKIP LOCKED` резервирует запись на 15 секунд и сразу освобождает блокировку. Для одного рейса сначала отправляется самая ранняя неотправленная запись. Ожидание подтверждения Kafka происходит вне транзакции PostgreSQL. После подтверждения заполняется `sent_at`.

Ключ сообщения равен ID рейса. Kafka направляет события одного рейса в одну партицию. У `booking-events` и `booking-events.DLT` по три партиции и одна реплика. Обработчик группы `notifications` сохраняет уведомление в PostgreSQL. Если процесс остановится между подтверждением Kafka и обновлением `sent_at`, событие может прийти повторно. Уникальный `event_id` и `ON CONFLICT DO NOTHING` гарантируют одну запись уведомления на событие.

### Покупка и чтение уведомлений

Выполните команды в Bash из корня проекта после запуска Compose. Нужны `curl` и `jq`. Функция создаёт нового пассажира и получает JWT. Для проверки создаётся отдельный рейс с вылетом через семь дней.

```bash
BASE=http://127.0.0.1:8080/api/v1
login_demo() {
  local email="$1" password='Lab6DemoPassword123!'
  curl -fsS "$BASE/auth/register" -H 'Content-Type: application/json' \
    -d "{\"fullName\":\"TEST PASSENGER\",\"email\":\"$email\",\"password\":\"$password\"}" >/dev/null || return 1
  curl -fsS "$BASE/auth/login" -H 'Content-Type: application/json' \
    -d "{\"email\":\"$email\",\"password\":\"$password\"}" | jq -er '.accessToken'
}
TOKEN=$(login_demo "lab6-$(date +%s)@example.com")
FLIGHT=$(curl -fsS "$BASE/flights" -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"flightNumber\":\"LAB6\",\"departureICAO\":\"UUEE\",\"arrivalICAO\":\"ULLI\",\"departureTime\":\"$(date -u -d '+7 days' +%FT%TZ)\",\"arrivalTime\":\"$(date -u -d '+7 days +2 hours' +%FT%TZ)\",\"capacity\":10}" | jq -er '.id')
buy() {
  curl -i "$BASE/me/bookings" -H "Authorization: Bearer $1" \
    -H "Idempotency-Key: $2" -H 'Content-Type: application/json' \
    -d "{\"flightId\":$FLIGHT,\"seatNumber\":\"$3\",\"serviceClass\":\"ECONOMY\",\"price\":15000}"
}
notifications() {
  curl -fsS "$BASE/me/notifications" -H "Authorization: Bearer $1" | jq
}
KEY=$(cat /proc/sys/kernel/random/uuid)
buy "$TOKEN" "$KEY" 1A
buy "$TOKEN" "$KEY" 1A
notifications "$TOKEN"
```

Оба ответа имеют статус `201` и один ID брони. После обработки события в списке появляется одно уведомление. При пустом списке повторите GET через несколько секунд. Адрес получателя берётся из `sub` проверенного JWT. Список поддерживает пагинацию, по умолчанию новые уведомления идут первыми.

### Проверка Kafka

```bash
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server localhost:9092 --describe --topic booking-events
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic booking-events --from-beginning \
  --property print.key=true --property print.partition=true
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 --describe --group notifications
```

Остановите консольный consumer сочетанием Ctrl+C. В выводе группы `LAG` показывает отставание по каждой партиции. После обработки всех сообщений оно должно стать нулевым.

### Проверка повторов и DLT

Включите имитацию ошибки только на время проверки. Для адресов с окончанием `@fail.test` обработчик выполнит первую попытку и два повтора с интервалом в секунду. После третьего сбоя событие попадёт в ту же партицию `booking-events.DLT`. Покупка останется в базе.

```bash
APP_NOTIFICATIONS_SIMULATE_FAILURE=true docker compose up -d --force-recreate app
# Дождитесь готовности приложения через /actuator/health.
FAIL_TOKEN=$(login_demo "lab6-$(date +%s)@fail.test")
buy "$FAIL_TOKEN" "$(cat /proc/sys/kernel/random/uuid)" 2A
docker compose logs -f app | grep 'Simulated notification failure'
```

Сверьте три строки с одинаковым `eventId`, остановите просмотр логов и прочитайте DLT. После проверки отключите имитацию.

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic booking-events.DLT --from-beginning \
  --property print.key=true --property print.partition=true
# Ctrl+C
APP_NOTIFICATIONS_SIMULATE_FAILURE=false docker compose up -d --force-recreate app
```

### Проверка Transactional Outbox при остановке Kafka

Дождитесь готовности приложения и остановите только брокер. После покупки найдите строку с ID новой брони и пустым `sent_at`. При недоступной Kafka в логах появится ошибка отправки с `eventId`. После запуска брокера дождитесь повторной отправки и проверьте уведомления.

```bash
docker compose stop kafka
buy "$TOKEN" "$(cat /proc/sys/kernel/random/uuid)" 3A
docker compose exec postgres psql -U app -d app -c \
  "SELECT booking_id, event_id, sent_at FROM outbox WHERE flight_id = $FLIGHT ORDER BY id"
docker compose logs app | grep 'Failed to publish event'
docker compose start kafka
notifications "$TOKEN"
```

Отправка может занять несколько секунд после восстановления брокера. Повторите SQL-запрос и GET, чтобы увидеть заполненный `sent_at` и новое уведомление. Прямая отправка после коммита без outbox при сбое брокера оставила бы покупку без уведомления. Здесь событие сохраняется в PostgreSQL до подтверждения доставки.


## REST API

Приложение предоставляет REST API для управления пользователями, рейсами и бронированиями авиабилетов. Обмен данными между клиентом и сервером осуществляется в формате JSON.

Базовый URL: `http://localhost:8080/api/v1`

### Документация API

Документация API автоматически генерируется с помощью Springdoc OpenAPI.

- [Swagger UI](http://localhost:8080/docs)
- [OpenAPI JSON](http://localhost:8080/v3/api-docs)
- [OpenAPI YAML](http://localhost:8080/v3/api-docs.yaml)

### Аутентификация и авторизация

Роли проекта — `PASSENGER` (обычный пользователь, аналог `USER` в задании) и `ADMIN` (администратор). При регистрации назначается `PASSENGER`, а пароль сохраняется в виде BCrypt-хеша. JWT подписывается алгоритмом HS256, содержит email, ID пользователя, роли и время окончания действия. Сервер проверяет подпись и срок действия токена при запросах.

Для примеров ниже используйте `curl` и `jq`. Зарегистрируйте тестового пассажира.

```bash
BASE=http://127.0.0.1:8080/api/v1
curl -i -X POST "$BASE/auth/register" \
  -H 'Content-Type: application/json' \
  -d '{"fullName":"TEST PASSENGER","email":"lab5@example.com","password":"Lab5TestPassword123!"}'
```

Успешная регистрация возвращает `201 Created`, повторная регистрация этого email — `409 Conflict`. Получите токен через вход.

```bash
TOKEN=$(curl -fsS -X POST "$BASE/auth/login" \
  -H 'Content-Type: application/json' \
  -d '{"email":"lab5@example.com","password":"Lab5TestPassword123!"}' | jq -r '.accessToken')

curl -i "$BASE/flights"
curl -i "$BASE/me/bookings"
curl -i -H "Authorization: Bearer $TOKEN" "$BASE/me/bookings"
```

Ожидаемые статусы — `200`, `401`, `200` соответственно. С неверным паролем `POST /auth/login` возвращает `401 ProblemDetail`.

Для назначения роли администратора на локальной базе выполните:

```bash
docker compose exec postgres psql -U app -d app \
  -c "UPDATE users SET role='ADMIN' WHERE email='lab5@example.com'"
```

После изменения роли войдите заново и получите новый JWT. Пассажир получает `403 Forbidden` при попытке удалить рейс или открыть чужую бронь. Администратор может удалить существующий рейс без связанных бронирований с ответом `204 No Content`.

#### Правила доступа

| Эндпоинты | Доступ |
|---|---|
| `POST /api/v1/auth/register`, `POST /api/v1/auth/login` | Все |
| `GET /api/v1/flights`, `GET /api/v1/flights/{id}` | Все |
| `POST /api/v1/flights`, `PATCH /api/v1/flights/{id}` | Авторизованные пользователи |
| `/api/v1/users/**`, `/api/v1/bookings/**` | ADMIN |
| `/api/v1/me/bookings/**` | PASSENGER / ADMIN, только собственные бронирования |
| `GET /api/v1/me/notifications` | PASSENGER / ADMIN, только собственные уведомления |
| `DELETE /api/**` | ADMIN |
| `/docs`, `/v3/api-docs`, `/v3/api-docs.yaml`, `/actuator/health` | Все |
| `/actuator/info`, `/actuator/metrics` | Авторизованные пользователи |

### Кэш Redis

`GET /api/v1/flights/{id}` кэширует DTO `FlightResponse` в Redis под ключом `flights::<id>`. Формат значения — JSON, TTL — 10 минут. Изменение и удаление рейса сбрасывают ключ после успешной операции. Списки и персональные бронирования не кэшируются.

Для проверки первого и повторного чтения запустите приложение с профилем `dev` и включённым SQL-логированием. Выполните:

```bash
curl -fsS "$BASE/flights/1"
curl -fsS "$BASE/flights/1"
docker compose exec redis redis-cli --raw get flights::1
docker compose exec redis redis-cli ttl flights::1
```

Первый GET после истечения TTL или сброса кэша обращается к PostgreSQL, повторный — к Redis. Redis показывает читаемый JSON и оставшееся время жизни ключа. Авторизованным запросом `PATCH /api/v1/flights/1` измените, например, `flightNumber`; после успешного обновления ключ исчезнет, а следующий GET вернёт и закэширует новые данные.

### Эндпоинты

#### Пользователи (Users)

| Метод | Эндпоинт | Описание |
|---|---|---|
| `GET` | `/api/v1/users` | Получение списка пользователей |
| `GET` | `/api/v1/users/{id}` | Получение пользователя по ID |
| `POST` | `/api/v1/users` | Создание пользователя |
| `PATCH` | `/api/v1/users/{id}` | Частичное обновление пользователя |
| `DELETE` | `/api/v1/users/{id}` | Удаление пользователя |

#### Рейсы (Flights)

| Метод | Эндпоинт | Описание |
|---|---|---|
| `GET` | `/api/v1/flights` | Получение списка рейсов |
| `GET` | `/api/v1/flights/{id}` | Получение рейса по ID |
| `POST` | `/api/v1/flights` | Создание рейса |
| `PATCH` | `/api/v1/flights/{id}` | Частичное обновление рейса |
| `DELETE` | `/api/v1/flights/{id}` | Удаление рейса |

#### Бронирования (Bookings)

| Метод | Эндпоинт | Описание |
|---|---|---|
| `GET` | `/api/v1/bookings` | Получение списка бронирований |
| `GET` | `/api/v1/bookings/{id}` | Получение бронирования по ID |
| `POST` | `/api/v1/bookings` | Создание бронирования |
| `PATCH` | `/api/v1/bookings/{id}` | Частичное обновление бронирования |
| `DELETE` | `/api/v1/bookings/{id}` | Удаление бронирования |

#### Мои бронирования

| Метод | Эндпоинт | Описание |
|---|---|---|
| `GET` | `/api/v1/me/bookings` | Мои бронирования с пагинацией |
| `GET` | `/api/v1/me/bookings/{id}` | Получение своей брони |
| `POST` | `/api/v1/me/bookings` | Создание своей брони |
| `PATCH` | `/api/v1/me/bookings/{id}` | Изменение или отмена своей брони |

При создании собственной брони передайте `flightId`, `seatNumber`, `serviceClass` и `price`. Сервер берёт ID пассажира из проверенного JWT. Обязательный заголовок `Idempotency-Key` содержит UUID. Ключ действует 24 часа. Лимит составляет пять попыток за 60 секунд на пользователя, включая повторы.

### HTTP-статусы

| Статус | Описание |
|---|---|
| `200 OK` | Успешное получение или обновление ресурса |
| `201 Created` | Ресурс успешно создан |
| `204 No Content` | Ресурс успешно удалён |
| `400 Bad Request` | Некорректные входные данные |
| `401 Unauthorized` | Нет действительного JWT или неверные учётные данные |
| `403 Forbidden` | Недостаточно прав или бронь принадлежит другому пользователю |
| `404 Not Found` | Запрашиваемый ресурс не найден |
| `409 Conflict` | Нарушение бизнес-правила |
| `422` | Повторное использование ключа идемпотентности с другим телом |
| `429 Too Many Requests` | Превышен лимит покупок, время ожидания указано в `Retry-After` |

При создании ресурса через CRUD сервер возвращает статус `201 Created`, тело созданного ресурса и заголовок `Location` с URI созданного ресурса.

При успешном удалении сервер возвращает статус `204 No Content` без тела ответа.

### DTO и валидация

Для передачи данных между клиентом и сервером используются DTO (Data Transfer Object), реализованные с помощью Java `record`.

Для каждой сущности предусмотрены три типа DTO:

- `CreateRequest` - создание ресурса.
- `UpdateRequest` - частичное обновление ресурса.
- `Response` - представление ресурса в ответе сервера.

Преобразование доменных сущностей в DTO и обратно выполняется мапперами. Доменные сущности не передаются напрямую через REST API.

Валидация входных данных осуществляется с помощью Jakarta Bean Validation и аннотации `@Valid` в контроллерах.

| Поле | Ограничение |
|---|---|
| `fullName` | Непустая строка, не более 255 символов |
| `email` | Корректный формат email, не более 255 символов |
| `password` | От 8 до 128 символов |
| `flightNumber` | Непустая строка, не более 10 символов |
| `departureICAO` | Четыре заглавные латинские буквы |
| `arrivalICAO` | Четыре заглавные латинские буквы |
| `capacity` | Положительное целое число |
| `userId` | Положительное целое число |
| `flightId` | Положительное целое число |
| `seatNumber` | Непустая строка, не более 5 символов |
| `price` | Положительное число |

При нарушении ограничений валидации сервер возвращает статус `400 Bad Request`.

### Перечисления

| Перечисление | Допустимые значения |
|---|---|
| `UserRole` | `PASSENGER`, `ADMIN` |
| `ServiceClass` | `ECONOMY`, `BUSINESS`, `FIRST` |
| `BookingStatus` | `PENDING`, `CONFIRMED`, `CANCELLED` |

### Бизнес-правила

Бизнес-логика реализуется на уровне сервисного слоя.

1. **Наличие свободных мест.** Бронирование допускается только при наличии свободных мест на рейсе. При отсутствии свободных мест выбрасывается исключение `NotEnoughSeats`.
2. **Временное ограничение бронирования.** Бронирование закрывается за `app.booking.min-lead-minutes` минут до вылета (0 в `dev`, 30 в `prod`). При нарушении правила выбрасывается исключение `TooLateBooking`.

При нарушении бизнес-правил сервер возвращает статус `409 Conflict` и описание ошибки в формате `ProblemDetail`.

| Исключение | Условие возникновения | HTTP-статус |
|---|---|---|
| `NotFoundException` | Запрашиваемая сущность не существует | 404 |
| `NotEnoughSeats` | На рейсе отсутствуют свободные места | 409 |
| `TooLateBooking` | Время отправления рейса наступило или уже прошло | 409 |


### Обработка ошибок

Для централизованной обработки исключений используется класс `GlobalExceptionHandler` с аннотацией `@RestControllerAdvice`.

Ошибки представляются в стандартизированном формате Problem Details (RFC 9457) с использованием класса `ProblemDetail`.

| Исключение | HTTP-статус | Заголовок ошибки |
|---|---|---|
| `NotFoundException` | `404 Not Found` | Not Found |
| `NotEnoughSeats` | `409 Conflict` | Not Enough Seats |
| `TooLateBooking` | `409 Conflict` | Too Late to Book |

Сервисный слой не зависит от HTTP-статусов и формата HTTP-ответов. Преобразование исключений в HTTP-ответы осуществляется глобальным обработчиком.

Пример ответа при обращении к несуществующему ресурсу:

```json
{
    "type": "about:blank",
    "title": "Not Found",
    "status": 404,
    "detail": "User 42 not found",
    "instance": "/api/v1/users/42"
}
```

Пример ответа при отсутствии свободных мест на рейсе:

```json
{
    "type": "about:blank",
    "title": "Not Enough Seats",
    "status": 409,
    "detail": "Not enough seats on the flight",
    "instance": "/api/v1/bookings"
}
```

### Примеры запросов

#### Создание пользователя

`POST /api/v1/users`

```json
{
    "fullName": "Иван Иванов",
    "email": "ivan@example.com",
    "password": "SecurePassword123"
}
```

Пример ответа:

```http
HTTP/1.1 201 Created
Location: /api/v1/users/1
Content-Type: application/json
```

```json
{
    "id": 1,
    "fullName": "Иван Иванов",
    "email": "ivan@example.com",
    "role": "PASSENGER"
}
```

#### Обновление пользователя

`PATCH /api/v1/users/1`

```json
{
    "email": "new@example.com"
}
```

#### Создание рейса

`POST /api/v1/flights`

```json
{
    "flightNumber": "SU1701",
    "departureICAO": "UHWW",
    "arrivalICAO": "UUEE",
    "departureTime": "2027-06-01T10:00:00Z",
    "arrivalTime": "2027-06-01T18:30:00Z",
    "capacity": 180
}
```

#### Обновление рейса

`PATCH /api/v1/flights/1`

```json
{
    "capacity": 200
}
```

#### Создание бронирования

`POST /api/v1/bookings`

```json
{
    "userId": 1,
    "flightId": 1,
    "seatNumber": "12A",
    "serviceClass": "ECONOMY",
    "price": 25000.00
}
```

Пример ответа:

```json
{
    "id": 1,
    "userId": 1,
    "flightId": 1,
    "seatNumber": "12A",
    "serviceClass": "ECONOMY",
    "price": 25000.00,
    "status": "PENDING",
    "bookedAt": "2026-11-26T10:00:00Z"
}
```

#### Подтверждение бронирования

`PATCH /api/v1/bookings/1`

```json
{
    "status": "CONFIRMED"
}
```

#### Отмена бронирования

`PATCH /api/v1/bookings/1`

```json
{
    "status": "CANCELLED"
}
```

#### Удаление бронирования

`DELETE /api/v1/bookings/1`

Ответ:

```http
HTTP/1.1 204 No Content
```

### Особенности реализации

- API реализован в соответствии с принципами REST.
- Имена ресурсов представлены существительными во множественном числе.
- Версия API указывается в URL (`/api/v1`).
- Частичное обновление ресурсов осуществляется методом `PATCH`.
- Контроллеры отвечают за взаимодействие по HTTP, сервисы - за бизнес-логику, репозитории - за хранение данных.
- Для переиспользования общих операций используются абстрактные классы и Java Generics.
- Зависимости внедряются через конструкторы.
- Пароли хешируются на стороне сервера. Пароли и их хеши не возвращаются в ответах API.
- Аэропорты обозначаются кодами ICAO.
- Дата и время представлены типом `Instant` и передаются в формате ISO 8601.
- Стоимость билетов представлена типом `BigDecimal`.
- Начальный статус бронирования и время его создания устанавливаются доменной сущностью.
- Репозитории Spring Data JPA хранят данные в PostgreSQL.
- Создание, отмена, восстановление и удаление активной брони меняют счётчик занятых мест и запись о брони в одной транзакции. Рейсы и брони защищены оптимистической блокировкой по версии.
- Для одного рейса и номера места допускается только одна активная бронь. Отмена освобождает место, а восстановление проверяет время вылета, вместимость и доступность места. Конфликт возвращает `409`.
- При создании и редактировании рейса время прилёта должно быть позже вылета. Переданные в запросе даты должны быть в будущем. Некорректное расписание возвращает `400`.
- Конфигурация приложения хранится в `application.yml`.
