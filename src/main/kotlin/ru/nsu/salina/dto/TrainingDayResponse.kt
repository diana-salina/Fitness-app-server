package ru.nsu.salina.dto

data class TrainingDayResponse(
    val day: Int,
    val focus: String,
    val exercises: List<ExerciseResponse>
)
