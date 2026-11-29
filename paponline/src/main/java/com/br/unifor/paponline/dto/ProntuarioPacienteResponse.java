package com.br.unifor.paponline.dto;

import java.time.LocalDateTime;

/** Resumo de um estudante sob responsabilidade do profissional (sem conteúdo clínico). */
public record ProntuarioPacienteResponse(
        Long alunoId,
        String nome,
        String matricula,
        String curso,
        long totalAtendimentos,
        long realizados,
        long registros,
        long pendentesDeRegistro,
        LocalDateTime ultimoAtendimento,
        LocalDateTime proximoAtendimento
) {
}
