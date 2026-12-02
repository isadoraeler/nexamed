package com.nexamed.api.medico;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/medicos")
public class MedicoController {

    private final MedicoService service;

    public MedicoController(MedicoService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<MedicoResponse> cadastrar(@Valid @RequestBody MedicoRequest dados) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(MedicoResponse.de(service.cadastrar(dados)));
    }

    @GetMapping
    public List<MedicoResumoResponse> listar(@RequestParam(required = false) Long especialidadeId) {
        return service.listar(especialidadeId).stream().map(MedicoResumoResponse::de).toList();
    }
}