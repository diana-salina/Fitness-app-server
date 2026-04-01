package ru.nsu.salina.exception

class PlanGenerationException : RuntimeException(
    "Не удалось сформировать тренировочный план с учетом указанных противопоказаний."
)
