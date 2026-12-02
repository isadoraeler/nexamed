package com.nexamed.api.medico;

import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.NaoEncontradoException;
import com.nexamed.api.especialidade.Especialidade;
import com.nexamed.api.especialidade.EspecialidadeRepository;
import com.nexamed.api.usuario.Perfil;
import com.nexamed.api.usuario.Usuario;
import com.nexamed.api.usuario.UsuarioRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MedicoService {

    private final MedicoRepository medicoRepository;
    private final UsuarioRepository usuarioRepository;
    private final EspecialidadeRepository especialidadeRepository;
    private final PasswordEncoder passwordEncoder;

    public MedicoService(MedicoRepository medicoRepository,
                         UsuarioRepository usuarioRepository,
                         EspecialidadeRepository especialidadeRepository,
                         PasswordEncoder passwordEncoder) {
        this.medicoRepository = medicoRepository;
        this.usuarioRepository = usuarioRepository;
        this.especialidadeRepository = especialidadeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Medico cadastrar(MedicoRequest dados) {
        if (usuarioRepository.existsByEmail(dados.email())) {
            throw new ConflitoException("Já existe um cadastro com este e-mail");
        }
        if (medicoRepository.existsByCrm(dados.crm())) {
            throw new ConflitoException("Já existe um médico com este CRM");
        }
        Especialidade especialidade = especialidadeRepository.findById(dados.especialidadeId())
                .orElseThrow(() -> new NaoEncontradoException("Especialidade não encontrada"));

        Usuario usuario = usuarioRepository.save(new Usuario(
                dados.nome(),
                dados.email(),
                passwordEncoder.encode(dados.senha()),
                Perfil.MEDICO));

        return medicoRepository.save(new Medico(usuario, dados.crm(), especialidade));
    }

    @Transactional(readOnly = true)
    public List<Medico> listar(Long especialidadeId) {
        if (especialidadeId == null) {
            return medicoRepository.findAll(Sort.by("usuario.nome"));
        }
        if (!especialidadeRepository.existsById(especialidadeId)) {
            throw new NaoEncontradoException("Especialidade não encontrada");
        }
        return medicoRepository.findByEspecialidadeIdOrderByUsuarioNomeAsc(especialidadeId);
    }
}