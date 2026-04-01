package ru.nsu.salina.entity

import jakarta.persistence.*

@Entity
@Table(name = "exercise_difficulty")
class ExerciseDifficulty {
    @Id
    var id: Long = 0
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exercise_id")
    var exercise: Exercise? = null
    var difficulty: String = ""
    var repetitions: Short? = null
    var duration: String? = null
}
