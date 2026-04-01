package ru.nsu.salina.entity

import jakarta.persistence.*

@Entity
@Table(name = "restriction")
class Restriction {
    @Id
    var id: Long = 0
    var description: String = ""
}
