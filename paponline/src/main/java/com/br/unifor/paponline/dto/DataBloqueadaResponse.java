package com.br.unifor.paponline.dto;

import com.br.unifor.paponline.entidades.DataBloqueada;

import java.time.LocalDate;

public record DataBloqueadaResponse(
        Long id,
        LocalDate dataInicio,
        LocalDate dataFim,
        String descricao,
        String tipo,
        int horariosBloqueados,
        int atendimentosAfetados
) {
    public static DataBloqueadaResponse from(DataBloqueada d) {
        return from(d, 0, 0);
    }

    public static DataBloqueadaResponse from(DataBloqueada d, int horariosBloqueados, int atendimentosAfetados) {
        return new DataBloqueadaResponse(d.getId(), d.getDataInicio(), d.getDataFim(), d.getDescricao(),
                d.getTipo(), horariosBloqueados, atendimentosAfetados);
    }
}
