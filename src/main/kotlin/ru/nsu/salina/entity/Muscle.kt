package ru.nsu.salina.entity

import jakarta.persistence.*

@Entity
@Table(name = "muscle")
class Muscle {
    @Id
    var id: Long = 0
    var name: String = ""
    @Column(name = "muscle_group")
    var muscleGroup: String = ""
}
