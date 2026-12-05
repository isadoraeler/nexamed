package com.nexamed.api.consulta;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/consultas")
public class ConsultaController {

    private final AgendamentoService agendamentoService;

    public ConsultaController(AgendamentoService agendamentoService) {
        this.agendamentoService = agendamentoService;
    }

    @PostMapping
    @PreAuthorize("hasRole('PACIENTE')")
    public ResponseEntity<ConsultaResponse> agendar(@Valid @RequestBody ConsultaRequest dados,
                                                    Authentication autenticacao) {
        Consulta consulta = agendamentoService.agendar(autenticacao.getName(), dados);
        return ResponseEntity.status(HttpStatus.CREATED).body(ConsultaResponse.de(consulta));
    }
}