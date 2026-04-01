package ru.nsu.salina.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import ru.nsu.salina.entity.Exercise

interface ExerciseRepository : JpaRepository<Exercise, Long> {

    @Query("""
        SELECT DISTINCT e FROM Exercise e
        JOIN e.muscles m
        WHERE m.muscleGroup = :muscleGroup
        AND (
            :emptyRestrictions = true
            OR NOT EXISTS (
                SELECT r FROM Restriction r
                WHERE r MEMBER OF e.restrictions
                AND r.id IN :restrictionIds
            )
        )
    """)
    fun findByMuscleGroupExcludingRestrictions(
        @Param("muscleGroup") muscleGroup: String,
        @Param("restrictionIds") restrictionIds: List<Long>,
        @Param("emptyRestrictions") emptyRestrictions: Boolean
    ): List<Exercise>
}
