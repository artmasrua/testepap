package com.br.unifor.paponline.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RegistroAtendimentoRequest(
        String demanda,
        String intervencao,
        String evolucao,
        String encaminhamentos,
        String motivoCorrecao
) {
    @Override
    public String toString() {
        // Nunca registrar conteúdo clínico em log.
        return "RegistroAtendimentoRequest[conteúdo clínico omitido]";
    }
}
