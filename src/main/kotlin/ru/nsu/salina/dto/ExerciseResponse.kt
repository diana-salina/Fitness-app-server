package ru.nsu.salina.dto

data class ExerciseResponse(
    val name: String,
    val technique: String,
    val repetitions: Int?,
    val duration: String?
)
