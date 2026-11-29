package com.br.unifor.paponline.dto;

import java.time.LocalDate;

public record DataBloqueadaRequest(LocalDate dataInicio, LocalDate dataFim, String descricao, String tipo) {
}
