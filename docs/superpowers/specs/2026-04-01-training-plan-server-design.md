# Training Plan Server — Design Spec
Date: 2026-04-01

## Overview

Kotlin + Spring Boot REST-сервер, генерирующий 14-дневный тренировочный план с учётом индивидуальных противопоказаний пользователя. База данных PostgreSQL (`exercises_db`) уже существует и заполнена данными.

---

## Tech Stack

- **Language:** Kotlin, JVM 17
- **Framework:** Spring Boot
- **ORM:** Hibernate / Spring Data JPA
- **DB:** PostgreSQL
- **Build:** Gradle Kotlin DSL
- **Package root:** `ru.nsu.salina`

**Зависимости (`build.gradle.kts`):**
- `spring-boot-starter-web`
- `spring-boot-starter-data-jpa`
- `org.postgresql:postgresql`

---

## Database Schema (existing)

```
muscle          (id, name, muscle_group ∈ {'ноги','руки','кор'})
restriction     (id, description)
exercise        (id, name, technique)
exercise_difficulty (id, exercise_id, difficulty ∈ {'Легкая','Средняя'}, repetitions SMALLINT?, duration VARCHAR?)
exercise_muscle     (exercise_id, muscle_id)          -- M:M
exercise_restriction (exercise_id, restriction_id)    -- M:M
```

Каждое упражнение имеет обе сложности (`Легкая` и `Средняя`), но код должен быть готов к отсутствию одной из них.

---

## Package Structure

```
ru.nsu.salina/
├── controller/
│   └── TrainingPlanController.kt
├── service/
│   ├── TrainingPlanService.kt
│   └── ExerciseSelectionService.kt
├── repository/
│   ├── ExerciseRepository.kt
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
    └── GlobalExceptionHandler.kt
```

---

## API Endpoints

### `GET /training-plan`

Генерирует 14-дневный тренировочный план.

**Query params:** `contraindication_ids[]=1&contraindication_ids[]=3` (может быть пустым)

**Response 200:**
```json
[
  {
    "day": 1,
    "focus": "Ноги",
    "exercises": [
      {
        "name": "Приседания с собственным весом",
        "technique": "...",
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

Ровно 14 элементов. Для дней отдыха `exercises` — пустой массив.
Поле `repetitions` или `duration` — ровно одно из них не-null в зависимости от упражнения.

**Response 422:**
```json
{
  "error": "422",
  "message": "Не удалось сформировать тренировочный план с учетом указанных противопоказаний."
}
```

---

### `GET /contraindications`

Возвращает все доступные противопоказания.

**Response 200:**
```json
[
  { "id": 1, "name": "Избыточный вес" },
  { "id": 2, "name": "Травмы и заболевания позвоночника" }
]
```

Поле `name` маппится из `restriction.description`.

---

## 14-Day Schedule

Паттерн: `ноги → кор → руки → отдых` (повторяется). 14 дней = 4 цикла нагрузки (последний неполный).

| День | Фокус  | Цикл нагрузки |
|------|--------|---------------|
| 1    | Ноги   | 1             |
| 2    | Кор    | 1             |
| 3    | Руки   | 1             |
| 4    | Отдых  | —             |
| 5    | Ноги   | 2             |
| 6    | Кор    | 2             |
| 7    | Руки   | 2             |
| 8    | Отдых  | —             |
| 9    | Ноги   | 3             |
| 10   | Кор    | 3             |
| 11   | Руки   | 3             |
| 12   | Отдых  | —             |
| 13   | Ноги   | 4             |
| 14   | Кор    | 4             |

---

## Load Progression (CycleConfig)

Хранится как sealed class или data object в коде:

| Цикл | Упражнений (N) | Кругов | Позиции «Средняя» | Позиции «Лёгкая» |
|------|---------------|--------|-------------------|------------------|
| 1    | 5             | 3      | 4                 | 1,2,3,5          |
| 2    | 6             | 3      | 2,5               | 1,3,4,6          |
| 3    | 6             | 4      | 2,5               | 1,3,4,6          |
| 4    | 6             | 4      | 2,4,5             | 1,3,6            |

---

## Exercise Selection Algorithm

Выполняется для каждого тренировочного дня (не отдыха):

### Шаг 1: Запрос к БД
Один JPQL-запрос на группу мышц. Возвращает все упражнения данной группы, у которых нет пересечений с противопоказаниями пользователя:

```jpql
SELECT DISTINCT e FROM Exercise e
JOIN e.muscles m
WHERE m.muscleGroup = :muscleGroup
AND (
    :emptyRestrictions = true
    OR NOT EXISTS (
        SELECT r FROM e.restrictions r WHERE r.id IN :restrictionIds
    )
)
```

### Шаг 2: Формирование пулов
Из результата формируются два пула:
- `mediumPool` — упражнения с `ExerciseDifficulty(difficulty = "Средняя")`
- `easyPool` — упражнения с `ExerciseDifficulty(difficulty = "Легкая")`

### Шаг 3: Набор по мышечному покрытию
Для каждого пула независимо:
1. Группируем упражнения по мышцам (`Map<Muscle, List<Exercise>>`)
2. Перемешиваем список упражнений в каждой группе (`shuffle()`)
3. Перемешиваем порядок мышц
4. Первый проход: берём по одному упражнению с начала каждой мышечной группы
5. Если нужно больше — повторяем проход (повторные мышцы допустимы)
6. Если пул не может набрать нужное количество → `PlanGenerationException`

### Шаг 4: Сборка финального списка
Финальный список из N упражнений собирается по фиксированным позициям цикла:
- На позиции «Средняя» ставятся упражнения из `mediumPool`
- На позиции «Лёгкая» — из `easyPool`
- Для каждого упражнения берётся соответствующий `ExerciseDifficulty`

---

## Error Handling

- `PlanGenerationException` (runtime) — бросается когда невозможно набрать нужное количество упражнений
- `GlobalExceptionHandler` (`@ControllerAdvice`) перехватывает исключение и возвращает HTTP 422 + `ErrorResponse`
- Невалидные `contraindication_ids` (несуществующие в БД) — игнорируются, JPQL просто не найдёт совпадений

---

## Entities (JPA mapping)

| Kotlin class        | DB table              | Key relations                          |
|---------------------|-----------------------|----------------------------------------|
| `Exercise`          | `exercise`            | `@OneToMany` difficulties, `@ManyToMany` muscles, restrictions |
| `ExerciseDifficulty`| `exercise_difficulty` | `@ManyToOne` exercise                  |
| `Muscle`            | `muscle`              | —                                      |
| `Restriction`       | `restriction`         | —                                      |
