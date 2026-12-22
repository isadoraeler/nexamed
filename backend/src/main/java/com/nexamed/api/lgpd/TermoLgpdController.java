package com.nexamed.api.lgpd;

import com.nexamed.api.erro.NaoEncontradoException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/termo-lgpd")
public class TermoLgpdController {

    private final TermoLgpdService termoLgpdService;

    public TermoLgpdController(TermoLgpdService termoLgpdService) {
        this.termoLgpdService = termoLgpdService;
    }

    @GetMapping
    public TermoLgpdResponse termo() {
        return termoLgpdService.obterTermo();
    }

    @GetMapping("/{versao}")
    public TermoLgpdResponse versao(@PathVariable String versao) {
        return termoLgpdService.obterPorVersao(versao)
                .orElseThrow(() -> new NaoEncontradoException("Versão do termo não encontrada"));
    }
}
