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

### Приложение, PostgreSQL и Redis через Compose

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

Compose дожидается готовности PostgreSQL и Redis и запускает приложение с профилем `prod`. В сети Compose адрес базы — `postgres:5432`, а Redis — `redis:6379`. С хоста PostgreSQL доступен на порту `DB_PORT`, Redis — на порту `6379`.

[Swagger UI](http://127.0.0.1:8080/docs) открывается без авторизации. Для защищённых запросов нажмите **Authorize** и введите JWT, полученный при входе. Actuator публикует `health`, `info` и `metrics`. При доступных PostgreSQL и Redis `/actuator/health` показывает `UP`. Для `info` и `metrics` используйте заголовок `Authorization: Bearer <JWT>`.

### Локальный запуск с профилем dev

Поднимите PostgreSQL и Redis через `docker compose up -d postgres redis`. Если уже запущен контейнер приложения, сначала выполните `docker compose stop app`, чтобы освободить порт 8080. В IntelliJ IDEA укажите `dev` в поле **Active profiles** и корень проекта как рабочую директорию. Из Linux, macOS или WSL запустите приложение так:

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

Запускайте из корня проекта с JDK 25. Для интеграционных тестов и полной сборки Docker должен быть доступен из того же терминала. Testcontainers создаёт отдельные PostgreSQL 17 и Redis 7, а Flyway подготавливает схему автоматически. Интеграционные тесты используют профиль `test`. Они проверяют транзакции бронирования, аутентификацию, принадлежность брони и JSON-кэш.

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

### Проверка конфликта при бронировании

Авторизуйтесь в Swagger токеном пассажира. Чтобы наблюдать SQL-запросы, используйте профиль `dev`.

1. В Swagger найдите ID будущего рейса со свободными местами.
2. Откройте сеанс PostgreSQL командой `docker compose exec postgres psql -U app -d app`. На локальной базе выполните команды ниже, заменив `1` на ID выбранного рейса.

   ```sql
   BEGIN;
   UPDATE flights SET version = version + 1 WHERE id = 1;
   ```

3. Оставив транзакцию открытой, отправьте из Swagger `POST /api/v1/me/bookings` для того же рейса. Например, передайте ID рейса, свободное место `12A`, класс `ECONOMY` и цену `12000`. Запрос приостановится на обновлении строки рейса.
4. Выполните `COMMIT;` в сеансе PostgreSQL. Запрос завершится с `409 Conflict` и заголовком `Concurrent Update` в теле `ProblemDetail`. Новая бронь и изменение счётчика откатятся. Их можно проверить в списке бронирований и запросом `SELECT booked_seats FROM flights WHERE id = 1;`.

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

При создании собственной брони передайте `flightId`, `seatNumber`, `serviceClass` и `price`. Сервер берёт ID пассажира из проверенного JWT.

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
