package ru.nsu.salina.repository

import org.springframework.data.jpa.repository.JpaRepository
import ru.nsu.salina.entity.Restriction

interface RestrictionRepository : JpaRepository<Restriction, Long>
