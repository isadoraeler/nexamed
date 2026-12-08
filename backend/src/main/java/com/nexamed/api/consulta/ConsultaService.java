package com.nexamed.api.consulta;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ConsultaService {

    private final ConsultaRepository consultaRepository;

    public ConsultaService(ConsultaRepository consultaRepository) {
        this.consultaRepository = consultaRepository;
    }

    @Transactional(readOnly = true)
    public List<ConsultaResponse> listarDoPaciente(String email, StatusConsulta status) {
        return filtrar(consultaRepository.findByPacienteUsuarioEmailOrderByDataHoraInicioAsc(email), status);
    }

    @Transactional(readOnly = true)
    public List<ConsultaResponse> listarDoMedico(String email, StatusConsulta status) {
        return filtrar(consultaRepository.findByMedicoUsuarioEmailOrderByDataHoraInicioAsc(email), status);
    }

    private List<ConsultaResponse> filtrar(List<Consulta> consultas, StatusConsulta status) {
        return consultas.stream()
                .filter(c -> status == null || c.getStatus() == status)
                .map(ConsultaResponse::de)
                .toList();
    }
}