package com.nexamed.api.horario;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/medicos/{medicoId}/horarios")
public class HorarioAtendimentoController {

    private final HorarioAtendimentoService service;

    public HorarioAtendimentoController(HorarioAtendimentoService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<HorarioAtendimentoResponse> cadastrar(
            @PathVariable Long medicoId,
            @Valid @RequestBody HorarioAtendimentoRequest dados) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(HorarioAtendimentoResponse.de(service.cadastrar(medicoId, dados)));
    }

    @GetMapping
    public List<HorarioAtendimentoResponse> listar(@PathVariable Long medicoId) {
        return service.listar(medicoId).stream().map(HorarioAtendimentoResponse::de).toList();
    }
}