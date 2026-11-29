package com.br.unifor.paponline.service;

import java.time.LocalDate;

/**
 * Datas iniciais do calendário (feriados nacionais, do Ceará e de Fortaleza, e recessos
 * usuais). A coordenação deve conferir com o calendário acadêmico oficial da Unifor e
 * ajustar pela tela "Calendário" do painel administrativo.
 */
final class CalendarioPadraoUnifor {

    private CalendarioPadraoUnifor() {
    }

    private static Object[] d(int a, int m, int dia, String descricao, String tipo) {
        LocalDate data = LocalDate.of(a, m, dia);
        return new Object[]{data, data, descricao, tipo};
    }

    private static Object[] p(LocalDate inicio, LocalDate fim, String descricao, String tipo) {
        return new Object[]{inicio, fim, descricao, tipo};
    }

    static final Object[][] DATAS = {
            // 2026
            d(2026, 1, 1, "Confraternização Universal", "FERIADO"),
            p(LocalDate.of(2026, 2, 16), LocalDate.of(2026, 2, 18), "Carnaval e Quarta-feira de Cinzas", "RECESSO"),
            d(2026, 3, 19, "Dia de São José (feriado estadual - CE)", "FERIADO"),
            d(2026, 3, 25, "Data Magna do Ceará (feriado estadual)", "FERIADO"),
            d(2026, 4, 2, "Quinta-feira Santa", "PONTO_FACULTATIVO"),
            d(2026, 4, 3, "Sexta-feira da Paixão", "FERIADO"),
            d(2026, 4, 21, "Tiradentes", "FERIADO"),
            d(2026, 5, 1, "Dia do Trabalho", "FERIADO"),
            d(2026, 6, 4, "Corpus Christi", "PONTO_FACULTATIVO"),
            d(2026, 8, 15, "Nossa Senhora da Assunção (feriado municipal - Fortaleza)", "FERIADO"),
            d(2026, 9, 7, "Independência do Brasil", "FERIADO"),
            d(2026, 10, 12, "Nossa Senhora Aparecida", "FERIADO"),
            d(2026, 11, 2, "Finados", "FERIADO"),
            d(2026, 11, 15, "Proclamação da República", "FERIADO"),
            d(2026, 11, 20, "Dia Nacional de Zumbi e da Consciência Negra", "FERIADO"),
            p(LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 31), "Recesso de fim de ano", "RECESSO"),
            // 2027
            d(2027, 1, 1, "Confraternização Universal", "FERIADO"),
            p(LocalDate.of(2027, 2, 8), LocalDate.of(2027, 2, 10), "Carnaval e Quarta-feira de Cinzas", "RECESSO"),
            d(2027, 3, 19, "Dia de São José (feriado estadual - CE)", "FERIADO"),
            d(2027, 3, 25, "Data Magna do Ceará (feriado estadual) e Quinta-feira Santa", "FERIADO"),
            d(2027, 3, 26, "Sexta-feira da Paixão", "FERIADO"),
            d(2027, 4, 21, "Tiradentes", "FERIADO"),
            d(2027, 5, 1, "Dia do Trabalho", "FERIADO"),
            d(2027, 5, 27, "Corpus Christi", "PONTO_FACULTATIVO"),
            d(2027, 8, 15, "Nossa Senhora da Assunção (feriado municipal - Fortaleza)", "FERIADO"),
            d(2027, 9, 7, "Independência do Brasil", "FERIADO"),
            d(2027, 10, 12, "Nossa Senhora Aparecida", "FERIADO"),
            d(2027, 11, 2, "Finados", "FERIADO"),
            d(2027, 11, 15, "Proclamação da República", "FERIADO"),
            d(2027, 11, 20, "Dia Nacional de Zumbi e da Consciência Negra", "FERIADO"),
            p(LocalDate.of(2027, 12, 24), LocalDate.of(2027, 12, 31), "Recesso de fim de ano", "RECESSO"),
    };
}
