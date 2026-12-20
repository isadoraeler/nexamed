package com.nexamed.api.lgpd;

import java.time.LocalDate;

public record TermoLgpdResponse(String versao, String titulo, String texto, LocalDate atualizadoEm, String hash) {}