package com.br.unifor.paponline.dto;

import com.br.unifor.paponline.entidades.RegistroAtendimento;

import java.time.LocalDateTime;

public record RegistroAtendimentoResponse(
        Long id,
        Long atendimentoId,
        Long alunoId,
        Long profissionalId,
        String autorNome,
        String tipo,
        Long registroOriginalId,
        String demanda,
        String intervencao,
        String evolucao,
        String encaminhamentos,
        String motivoCorrecao,
        LocalDateTime criadoEm
) {
    public static RegistroAtendimentoResponse from(RegistroAtendimento r, String autorNome) {
        return new RegistroAtendimentoResponse(r.getId(), r.getAtendimentoId(), r.getAlunoId(),
                r.getProfissionalId(), autorNome, r.getTipo(), r.getRegistroOriginalId(), r.getDemanda(),
                r.getIntervencao(), r.getEvolucao(), r.getEncaminhamentos(), r.getMotivoCorrecao(),
                r.getCriadoEm());
    }
}
