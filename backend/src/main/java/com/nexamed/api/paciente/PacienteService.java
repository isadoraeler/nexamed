package com.nexamed.api.paciente;

import com.nexamed.api.auditoria.AcaoAuditoria;
import com.nexamed.api.auditoria.AuditoriaService;
import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.ConsentimentoLgpdInvalidoException;
import com.nexamed.api.lgpd.TermoLgpdService;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class PacienteService {

    private final UsuarioRepository usuarioRepository;
    private final PacienteRepository pacienteRepository;
    private final PasswordEncoder passwordEncoder;
    private final TermoLgpdService termoLgpdService;
    private final AuditoriaService auditoriaService;
    private final Clock clock;

    public PacienteService(UsuarioRepository usuarioRepository,
                           PacienteRepository pacienteRepository,
                           PasswordEncoder passwordEncoder,
                           TermoLgpdService termoLgpdService,
                           AuditoriaService auditoriaService,
                           Clock clock) {
        this.usuarioRepository = usuarioRepository;
        this.pacienteRepository = pacienteRepository;
        this.passwordEncoder = passwordEncoder;
        this.termoLgpdService = termoLgpdService;
        this.auditoriaService = auditoriaService;
        this.clock = clock;
    }

    @Transactional
    public Paciente cadastrar(CadastroPacienteRequest dados) {
        if (usuarioRepository.existsByEmail(dados.email())) {
            throw new ConflitoException("Já existe um cadastro com este e-mail");
        }
        if (pacienteRepository.existsByCpf(dados.cpf())) {
            throw new ConflitoException("Já existe um cadastro com este CPF");
        }

        validarConsentimentoLgpd(dados);

        Usuario usuario = new Usuario(
                dados.nome(),
                dados.email(),
                passwordEncoder.encode(dados.senha()),
                Perfil.PACIENTE);
        usuarioRepository.save(usuario);

        Instant consentimentoEm = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Paciente paciente = new Paciente(
                usuario,
                dados.cpf(),
                dados.telefone(),
                dados.dataNascimento(),
                dados.consentimentoLgpd(),
                dados.termoVersao(),
                dados.termoHash(),
                consentimentoEm
        );
        Paciente pacienteSalvo = pacienteRepository.save(paciente);

        auditoriaService.registrar(
                dados.email(),
                AcaoAuditoria.CONSENTIMENTO_LGPD_REGISTRADO,
                "termoVersao=" + pacienteSalvo.getTermoVersao()
                        + ";termoHash=" + pacienteSalvo.getTermoHash()
                        + ";consentimentoEm=" + pacienteSalvo.getConsentimentoEm());

        return pacienteSalvo;
    }

    private void validarConsentimentoLgpd(CadastroPacienteRequest dados) {
        if (!dados.consentimentoLgpd()) {
            throw new ConsentimentoLgpdInvalidoException("É obrigatório aceitar o termo LGPD");
        }
        if (!termoLgpdService.validar(dados.termoVersao(), dados.termoHash())) {
            throw new ConsentimentoLgpdInvalidoException(
                    "Versão ou hash do termo não corresponde ao termo vigente. " +
                            "Informe o hash do termo vigente."
            );
        }
    }
}
