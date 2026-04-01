package ru.nsu.salina.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.nsu.salina.dto.ExerciseResponse
import ru.nsu.salina.entity.Exercise
import ru.nsu.salina.exception.PlanGenerationException
import ru.nsu.salina.repository.ExerciseRepository

@Service
class ExerciseSelectionService(
    private val exerciseRepository: ExerciseRepository
) {

    @Transactional(readOnly = true)
    fun selectExercises(
        muscleGroup: String,
        cycleConfig: CycleConfig,
        restrictionIds: List<Long>
    ): List<ExerciseResponse> {
        val allExercises = exerciseRepository.findByMuscleGroupExcludingRestrictions(
            muscleGroup = muscleGroup,
            restrictionIds = restrictionIds,
            emptyRestrictions = restrictionIds.isEmpty()
        )

        val mediumPool = allExercises.filter { ex -> ex.difficulties.any { it.difficulty == "Средняя" } }
        val easyPool   = allExercises.filter { ex -> ex.difficulties.any { it.difficulty == "Легкая"  } }

        val selectedMedium = selectFromPool(mediumPool, cycleConfig.mediumPositions.size)
        val selectedEasy   = selectFromPool(easyPool,   cycleConfig.easyPositions.size)

        val result = mutableListOf<ExerciseResponse>()
        var mediumIdx = 0
        var easyIdx   = 0
        for (pos in 1..cycleConfig.n) {
            when (pos) {
                in cycleConfig.mediumPositions -> {
                    val ex   = selectedMedium[mediumIdx++]
                    val diff = ex.difficulties.first { it.difficulty == "Средняя" }
                    result.add(ExerciseResponse(ex.name, ex.technique, diff.repetitions?.toInt(), diff.duration))
                }
                in cycleConfig.easyPositions -> {
                    val ex   = selectedEasy[easyIdx++]
                    val diff = ex.difficulties.first { it.difficulty == "Легкая" }
                    result.add(ExerciseResponse(ex.name, ex.technique, diff.repetitions?.toInt(), diff.duration))
                }
            }
        }
        return result
    }

    // Selects `needed` exercises from the pool ensuring muscle coverage variety.
    // Groups by muscle, shuffles within each group and across groups, then round-robins
    // until the required count is reached. Throws PlanGenerationException if impossible.
    private fun selectFromPool(pool: List<Exercise>, needed: Int): List<Exercise> {
        if (needed == 0) return emptyList()

        val muscleToExercises = mutableMapOf<Long, MutableList<Exercise>>()
        for (exercise in pool) {
            for (muscle in exercise.muscles) {
                muscleToExercises.getOrPut(muscle.id) { mutableListOf() }.add(exercise)
            }
        }
        muscleToExercises.values.forEach { it.shuffle() }

        val muscles     = muscleToExercises.keys.shuffled()
        val selected    = mutableListOf<Exercise>()
        val selectedIds = mutableSetOf<Long>()

        while (selected.size < needed) {
            var madeProgress = false
            for (muscleId in muscles) {
                if (selected.size >= needed) break
                val next = muscleToExercises[muscleId]?.firstOrNull { it.id !in selectedIds }
                if (next != null) {
                    selected.add(next)
                    selectedIds.add(next.id)
                    madeProgress = true
                }
            }
            if (!madeProgress) throw PlanGenerationException()
        }

        return selected
    }
}
