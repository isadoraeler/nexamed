package com.nexamed.api.especialidade;

import com.nexamed.api.erro.ConflitoException;
import com.nexamed.api.erro.NaoEncontradoException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class EspecialidadeService {

    private final EspecialidadeRepository repositorio;

    public EspecialidadeService(EspecialidadeRepository repositorio) {
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public List<Especialidade> listar() {
        return repositorio.findAll(Sort.by("nome"));
    }

    @Transactional
    public Especialidade criar(EspecialidadeRequest dados) {
        String nome = dados.nome().trim();
        if (repositorio.existsByNomeIgnoreCase(nome)) {
            throw new ConflitoException("Já existe uma especialidade com este nome");
        }
        return repositorio.save(new Especialidade(nome, dados.duracaoMinutos()));
    }

    @Transactional
    public Especialidade atualizar(Long id, EspecialidadeRequest dados) {
        Especialidade especialidade = repositorio.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("Especialidade não encontrada"));
        String nome = dados.nome().trim();
        if (repositorio.existsByNomeIgnoreCaseAndIdNot(nome, id)) {
            throw new ConflitoException("Já existe uma especialidade com este nome");
        }
        especialidade.atualizar(nome, dados.duracaoMinutos());
        return especialidade;
    }
}