package com.nexamed.api.consulta;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/consultas")
public class ConsultaController {

    private final AgendamentoService agendamentoService;
    private final ConsultaService consultaService;
    private final ConsultaStatusService statusService;

    public ConsultaController(AgendamentoService agendamentoService,
                              ConsultaService consultaService,
                              ConsultaStatusService statusService) {
        this.agendamentoService = agendamentoService;
        this.consultaService = consultaService;
        this.statusService = statusService;
    }

    @PostMapping
    @PreAuthorize("hasRole('PACIENTE')")
    public ResponseEntity<ConsultaResponse> agendar(@Valid @RequestBody ConsultaRequest dados,
                                                    Authentication autenticacao) {
        Consulta consulta = agendamentoService.agendar(autenticacao.getName(), dados);
        return ResponseEntity.status(HttpStatus.CREATED).body(ConsultaResponse.de(consulta));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PACIENTE','MEDICO')")
    public List<ConsultaResponse> listar(Authentication autenticacao,
                                         @RequestParam(required = false) StatusConsulta status) {
        boolean medico = autenticacao.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_MEDICO"));
        return medico
                ? consultaService.listarDoMedico(autenticacao.getName(), status)
                : consultaService.listarDoPaciente(autenticacao.getName(), status);
    }

    @PatchMapping("/{id}/cancelar")
    @PreAuthorize("hasRole('PACIENTE')")
    public ConsultaResponse cancelar(@PathVariable Long id, Authentication autenticacao) {
        Consulta consulta = statusService.cancelar(id, autenticacao.getName());
        return ConsultaResponse.de(consulta);
    }

    @PatchMapping("/{id}/concluir")
    @PreAuthorize("hasRole('MEDICO')")
    public ConsultaResponse concluir(@PathVariable Long id, Authentication autenticacao) {
        Consulta consulta = statusService.concluir(id, autenticacao.getName());
        return ConsultaResponse.de(consulta);
    }
}
