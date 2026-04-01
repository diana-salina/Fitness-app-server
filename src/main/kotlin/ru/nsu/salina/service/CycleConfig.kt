package ru.nsu.salina.service

data class CycleConfig(
    val n: Int,
    val rounds: Int,
    val mediumPositions: Set<Int>,
    val easyPositions: Set<Int>
)
