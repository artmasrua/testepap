package com.br.unifor.paponline.dto;

import com.br.unifor.paponline.entidades.SolicitacaoLgpd;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record SolicitacaoLgpdResponse(
        Long id,
        String protocolo,
        Long usuarioId,
        String titularNome,
        String titularEmail,
        String perfil,
        String tipo,
        String descricao,
        String status,
        String resposta,
        LocalDateTime criadoEm,
        LocalDate prazoResposta,
        LocalDateTime respondidoEm,
        boolean vencida
) {
    public static SolicitacaoLgpdResponse from(SolicitacaoLgpd s, String nome, String email, LocalDate hoje) {
        boolean aberta = "ABERTA".equals(s.getStatus()) || "EM_ANDAMENTO".equals(s.getStatus());
        boolean vencida = aberta && s.getPrazoResposta() != null && hoje.isAfter(s.getPrazoResposta());
        return new SolicitacaoLgpdResponse(s.getId(), s.getProtocolo(), s.getUsuarioId(), nome, email,
                s.getPerfil(), s.getTipo(), s.getDescricao(), s.getStatus(), s.getResposta(), s.getCriadoEm(),
                s.getPrazoResposta(), s.getRespondidoEm(), vencida);
    }
}
