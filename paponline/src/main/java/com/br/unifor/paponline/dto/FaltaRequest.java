package com.br.unifor.paponline.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Registro/avaliação de falta (RGN05). A justificativa é obrigatória quando justificada = true. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FaltaRequest(Boolean justificada, String justificativa) {
}
