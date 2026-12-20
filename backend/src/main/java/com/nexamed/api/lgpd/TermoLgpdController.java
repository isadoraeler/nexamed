package com.nexamed.api.lgpd;

import org.springframework.web.bind.annotation.GetMapping;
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
}
