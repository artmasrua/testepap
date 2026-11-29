package com.br.unifor.paponline;

import com.br.unifor.paponline.entidades.SolicitacaoAdaptacao;
import com.br.unifor.paponline.util.PrazoSolicitacao;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class PrazoSolicitacaoTest {

    @Test
    void cincoDiasUteisPulamFimDeSemanaEFeriado() {
        // Sexta 13/11/2026 + 5 dias úteis, com feriado em 20/11 (Consciência Negra).
        LocalDate inicio = LocalDate.of(2026, 11, 13);
        LocalDate semFeriado = PrazoSolicitacao.somarDiasUteis(inicio, 5, d -> false);
        LocalDate comFeriado = PrazoSolicitacao.somarDiasUteis(inicio, 5, d -> d.equals(LocalDate.of(2026, 11, 20)));

        assertEquals(LocalDate.of(2026, 11, 20), semFeriado);
        assertEquals(LocalDate.of(2026, 11, 23), comFeriado);
    }

    @Test
    void solicitacaoSoFicaAtrasadaQuandoAguardaOPapAposOPrazo() {
        SolicitacaoAdaptacao s = new SolicitacaoAdaptacao();
        s.setPrazoParecer(LocalDate.of(2026, 11, 20));
        s.setStatus("EM_ANALISE");

        assertFalse(PrazoSolicitacao.estaAtrasada(s, LocalDate.of(2026, 11, 20)));
        assertTrue(PrazoSolicitacao.estaAtrasada(s, LocalDate.of(2026, 11, 21)));

        s.setStatus("PENDENTE_DOCUMENTACAO");
        assertFalse(PrazoSolicitacao.estaAtrasada(s, LocalDate.of(2026, 12, 30)), "aguardando o estudante não conta");
        s.setStatus("DEFERIDA");
        assertFalse(PrazoSolicitacao.estaAtrasada(s, LocalDate.of(2026, 12, 30)));
    }
}
