package ru.nsu.salina.entity

import jakarta.persistence.*

@Entity
@Table(name = "exercise")
class Exercise {
    @Id
    var id: Long = 0
    var name: String = ""
    var technique: String = ""

    @OneToMany(mappedBy = "exercise", fetch = FetchType.EAGER)
    var difficulties: Set<ExerciseDifficulty> = emptySet()

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
        name = "exercise_muscle",
        joinColumns = [JoinColumn(name = "exercise_id")],
        inverseJoinColumns = [JoinColumn(name = "muscle_id")]
    )
    var muscles: Set<Muscle> = emptySet()

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
        name = "exercise_restriction",
        joinColumns = [JoinColumn(name = "exercise_id")],
        inverseJoinColumns = [JoinColumn(name = "restriction_id")]
    )
    var restrictions: Set<Restriction> = emptySet()
}
