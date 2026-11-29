package com.br.unifor.paponline.util;

import com.br.unifor.paponline.entidades.SolicitacaoAdaptacao;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;
import java.util.function.Predicate;

/**
 * RGN13: solicitações de adaptação devem ser analisadas em até 5 dias úteis.
 * Dias úteis desconsideram fins de semana e as datas bloqueadas do calendário
 * acadêmico (feriados e recessos).
 */
public final class PrazoSolicitacao {

    public static final int DIAS_UTEIS = 5;
    /** Status em que a análise depende do PAP (PENDENTE_DOCUMENTACAO aguarda o estudante). */
    public static final Set<String> STATUS_AGUARDANDO_PAP = Set.of("ENVIADA", "EM_ANALISE");

    private PrazoSolicitacao() {
    }

    public static LocalDate somarDiasUteis(LocalDate inicio, int dias, Predicate<LocalDate> naoUtil) {
        LocalDate data = inicio;
        int adicionados = 0;
        int guarda = 0;
        while (adicionados < dias && guarda++ < 400) {
            data = data.plusDays(1);
            if (ehDiaUtil(data, naoUtil)) adicionados++;
        }
        return data;
    }

    public static boolean ehDiaUtil(LocalDate data, Predicate<LocalDate> naoUtil) {
        DayOfWeek dia = data.getDayOfWeek();
        if (dia == DayOfWeek.SATURDAY || dia == DayOfWeek.SUNDAY) return false;
        return naoUtil == null || !naoUtil.test(data);
    }

    public static boolean estaAtrasada(SolicitacaoAdaptacao s, LocalDate hoje) {
        if (s == null || s.getPrazoParecer() == null || hoje == null) return false;
        return STATUS_AGUARDANDO_PAP.contains(s.getStatus()) && hoje.isAfter(s.getPrazoParecer());
    }
}
