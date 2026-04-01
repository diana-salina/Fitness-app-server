# Training Plan Server

Kotlin + Spring Boot REST-сервер, генерирующий 14-дневный тренировочный план на основе базы упражнений PostgreSQL с учётом противопоказаний пользователя.

---

## Tech Stack

| Компонент | Версия |
|-----------|--------|
| Kotlin | 2.1.0 |
| JVM | 17 |
| Spring Boot | 3.4.0 |
| Spring Data JPA / Hibernate | 6.x (включён в Boot 3.4) |
| PostgreSQL driver | управляется BOM |
| Build | Gradle 9.x (Kotlin DSL) |

---

## Требования

- JDK 17+
- PostgreSQL с базой `exercises_db` на `localhost:5432`
- Пользователь `postgres` / пароль `postgres` (меняется в `application.properties`)

### Схема БД (уже должна существовать)

```sql
muscle              (id, name, muscle_group)          -- 'ноги' | 'руки' | 'кор'
restriction         (id, description)
exercise            (id, name, technique)
exercise_difficulty (id, exercise_id, difficulty, repetitions SMALLINT?, duration VARCHAR?)
exercise_muscle     (exercise_id, muscle_id)           -- M:M
exercise_restriction(exercise_id, restriction_id)      -- M:M
```

> `difficulty` принимает значения `'Легкая'` и `'Средняя'`. Каждое упражнение в идеале имеет обе сложности; отсутствие одной из них допустимо — такое упражнение просто не попадёт в соответствующий пул.

---

## Быстрый старт

```bash
# клонировать / открыть папку проекта
cd server

# запустить (скачает зависимости при первом запуске)
./gradlew bootRun        # Linux / macOS / WSL
gradlew.bat bootRun      # Windows CMD
```

Сервер поднимается на **http://localhost:8080**.

### Сборка JAR

```bash
./gradlew bootJar
java -jar build/libs/server-1.0-SNAPSHOT.jar
```

---

## API

### `GET /contraindications`

Возвращает все доступные противопоказания.

```
GET http://localhost:8080/contraindications
```

**Response 200:**
```json
[
  { "id": 1, "name": "Избыточный вес" },
  { "id": 2, "name": "Травмы и заболевания позвоночника" }
]
```

Поле `name` маппится из `restriction.description`.

---

### `GET /training-plan`

Генерирует 14-дневный тренировочный план.

**Query params:** `contraindication_ids=1&contraindication_ids=3` (массив, может быть пустым или отсутствовать).

```
GET http://localhost:8080/training-plan
GET http://localhost:8080/training-plan?contraindication_ids=1&contraindication_ids=2
```

**Response 200** — ровно 14 объектов:
```json
[
  {
    "day": 1,
    "focus": "Ноги",
    "exercises": [
      {
        "name": "Приседания с собственным весом",
        "technique": "Встаньте прямо...",
        "repetitions": 12,
        "duration": null
      }
    ]
  },
  {
    "day": 4,
    "focus": "Отдых",
    "exercises": []
  }
]
```

Поля `repetitions` и `duration` взаимоисключающие: ровно одно из них не-null (в зависимости от упражнения).

**Response 422** — если с заданными противопоказаниями невозможно набрать нужное количество упражнений:
```json
{
  "error": "422",
  "message": "Не удалось сформировать тренировочный план с учетом указанных противопоказаний."
}
```

---

## Структура проекта

```
src/main/kotlin/ru/nsu/salina/
├── Main.kt                          # @SpringBootApplication + main()
├── controller/
│   └── TrainingPlanController.kt    # GET /training-plan, GET /contraindications
├── service/
│   ├── CycleConfig.kt               # data class: N упражнений, кол-во кругов, позиции по сложности
│   ├── ExerciseSelectionService.kt  # алгоритм подбора упражнений
│   └── TrainingPlanService.kt       # 14-дневное расписание + сборка плана
├── repository/
│   ├── ExerciseRepository.kt        # JPQL-запрос с фильтрацией по противопоказаниям
│   └── RestrictionRepository.kt
├── entity/
│   ├── Exercise.kt
│   ├── ExerciseDifficulty.kt
│   ├── Muscle.kt
│   └── Restriction.kt
├── dto/
│   ├── TrainingDayResponse.kt
│   ├── ExerciseResponse.kt
│   ├── ContraindicationResponse.kt
│   └── ErrorResponse.kt
└── exception/
    ├── PlanGenerationException.kt
    └── GlobalExceptionHandler.kt    # @RestControllerAdvice → HTTP 422
```

---

## Логика генерации плана

### Расписание 14 дней

| День | Фокус | Цикл нагрузки |
|------|-------|---------------|
| 1    | Ноги  | 1             |
| 2    | Кор   | 1             |
| 3    | Руки  | 1             |
| 4    | Отдых | —             |
| 5    | Ноги  | 2             |
| 6    | Кор   | 2             |
| 7    | Руки  | 2             |
| 8    | Отдых | —             |
| 9    | Ноги  | 3             |
| 10   | Кор   | 3             |
| 11   | Руки  | 3             |
| 12   | Отдых | —             |
| 13   | Ноги  | 4             |
| 14   | Кор   | 4             |

### Конфигурация циклов

| Цикл | Упражнений (N) | Кругов | Позиции «Средняя» | Позиции «Лёгкая» |
|------|---------------|--------|-------------------|------------------|
| 1    | 5             | 3      | 4                 | 1, 2, 3, 5       |
| 2    | 6             | 3      | 2, 5              | 1, 3, 4, 6       |
| 3    | 6             | 4      | 2, 5              | 1, 3, 4, 6       |
| 4    | 6             | 4      | 2, 4, 5           | 1, 3, 6          |

«Кругов» — сколько раз клиент должен пройти весь список упражнений подряд. Это метаданные для клиента; в API не возвращаются (не входят в спецификацию ответа).

### Алгоритм подбора упражнений (`ExerciseSelectionService`)

Для каждого тренировочного дня:

1. **Запрос к БД** — один JPQL-запрос возвращает все упражнения нужной группы мышц, у которых нет пересечений с противопоказаниями пользователя.

2. **Разделение на пулы:**
   - `mediumPool` — упражнения, имеющие вариант `difficulty = 'Средняя'`
   - `easyPool` — упражнения, имеющие вариант `difficulty = 'Легкая'`
   - Упражнение может входить в оба пула одновременно.

3. **Выборка с мышечным покрытием** (для каждого пула отдельно):
   - Упражнения группируются по конкретной мышце (`Muscle.id`).
   - Внутри каждой группы список перемешивается (`shuffle()`).
   - Порядок мышц также перемешивается.
   - Упражнения берутся по одному из каждой мышечной группы по кругу, пока не наберётся нужное количество (без повторений одного упражнения).
   - Если набрать нужное количество невозможно → `PlanGenerationException` → HTTP 422.

4. **Сборка финального списка** — упражнения расставляются по фиксированным позициям цикла: на позиции «Средняя» — из `mediumPool`, на позиции «Лёгкая» — из `easyPool`. Для каждого упражнения берётся соответствующий `ExerciseDifficulty`.

---

## Нюансы реализации

### Почему `Set`, а не `List` в сущности `Exercise`

У `Exercise` три коллекции с `FetchType.EAGER` (`difficulties`, `muscles`, `restrictions`). Использование `List` (Hibernate bag) для двух и более таких коллекций одновременно вызывает `MultipleBagFetchException` при старте. `Set` позволяет Hibernate загружать каждую коллекцию отдельным `SELECT`, избегая исключения.

### JPQL-запрос и пустой список противопоказаний

Стандартный `IN :restrictionIds` при пустом списке в ряде версий JPA/Hibernate генерирует невалидный SQL (`IN ()`). Запрос использует флаг `:emptyRestrictions`:

```jpql
AND (
    :emptyRestrictions = true
    OR NOT EXISTS (
        SELECT r FROM Restriction r
        WHERE r MEMBER OF e.restrictions
        AND r.id IN :restrictionIds
    )
)
```

Когда `emptyRestrictions = true`, ветка `NOT EXISTS` не вычисляется — все упражнения проходят фильтр.

### `ddl-auto=none`

Hibernate не трогает схему при старте. База данных считается существующей и корректной.

### Несуществующие `contraindication_ids`

Несуществующие ID противопоказаний в запросе игнорируются — JPQL просто не найдёт совпадений и пропустит упражнения без фильтрации.

---

## Конфигурация

`src/main/resources/application.properties`:

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/exercises_db
spring.datasource.username=postgres
spring.datasource.password=postgres
spring.jpa.hibernate.ddl-auto=none
spring.jpa.open-in-view=false
```
