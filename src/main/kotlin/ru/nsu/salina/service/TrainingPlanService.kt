package ru.nsu.salina.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.nsu.salina.dto.TrainingDayResponse

@Service
class TrainingPlanService(
    private val exerciseSelectionService: ExerciseSelectionService
) {

    private val cycleConfigs = mapOf(
        1 to CycleConfig(n = 5, rounds = 3, mediumPositions = setOf(4),       easyPositions = setOf(1, 2, 3, 5)),
        2 to CycleConfig(n = 6, rounds = 3, mediumPositions = setOf(2, 5),    easyPositions = setOf(1, 3, 4, 6)),
        3 to CycleConfig(n = 6, rounds = 4, mediumPositions = setOf(2, 5),    easyPositions = setOf(1, 3, 4, 6)),
        4 to CycleConfig(n = 6, rounds = 4, mediumPositions = setOf(2, 4, 5), easyPositions = setOf(1, 3, 6))
    )

    // null = rest day
    private val schedule: List<DaySpec?> = listOf(
        DaySpec("ноги", 1), DaySpec("кор", 1), DaySpec("руки", 1), null,
        DaySpec("ноги", 2), DaySpec("кор", 2), DaySpec("руки", 2), null,
        DaySpec("ноги", 3), DaySpec("кор", 3), DaySpec("руки", 3), null,
        DaySpec("ноги", 4), DaySpec("кор", 4)
    )

    @Transactional(readOnly = true)
    fun generatePlan(restrictionIds: List<Long>): List<TrainingDayResponse> =
        schedule.mapIndexed { index, daySpec ->
            val day = index + 1
            if (daySpec == null) {
                TrainingDayResponse(day = day, focus = "Отдых", exercises = emptyList())
            } else {
                val config    = cycleConfigs.getValue(daySpec.cycle)
                val exercises = exerciseSelectionService.selectExercises(daySpec.muscleGroup, config, restrictionIds)
                TrainingDayResponse(
                    day      = day,
                    focus    = daySpec.muscleGroup.replaceFirstChar { it.uppercaseChar() },
                    exercises = exercises
                )
            }
        }

    private data class DaySpec(val muscleGroup: String, val cycle: Int)
}
