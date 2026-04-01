package ru.nsu.salina.controller

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import ru.nsu.salina.dto.ContraindicationResponse
import ru.nsu.salina.dto.TrainingDayResponse
import ru.nsu.salina.repository.RestrictionRepository
import ru.nsu.salina.service.TrainingPlanService

@RestController
class TrainingPlanController(
    private val trainingPlanService: TrainingPlanService,
    private val restrictionRepository: RestrictionRepository
) {

    @GetMapping("/training-plan")
    fun getTrainingPlan(
        @RequestParam(name = "contraindication_ids", required = false) contraindicationIds: List<Long>?
    ): ResponseEntity<List<TrainingDayResponse>> =
        ResponseEntity.ok(trainingPlanService.generatePlan(contraindicationIds ?: emptyList()))

    @GetMapping("/contraindications")
    fun getContraindications(): ResponseEntity<List<ContraindicationResponse>> =
        ResponseEntity.ok(
            restrictionRepository.findAll().map { ContraindicationResponse(id = it.id, name = it.description) }
        )
}
