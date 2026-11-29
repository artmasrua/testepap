package com.br.unifor.paponline;

import com.br.unifor.paponline.entidades.AreaServico;
import com.br.unifor.paponline.entidades.Profissional;
import com.br.unifor.paponline.util.AreaProfissionalRegra;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Regressão do erro "O profissional não atende na área selecionada" (print do WhatsApp). */
class AreaProfissionalRegraTest {

    private static AreaServico area(long id, String nome) {
        AreaServico a = new AreaServico();
        a.setId(id);
        a.setNome(nome);
        return a;
    }

    private static Profissional profissional(String cargo, Long areaId) {
        Profissional p = new Profissional();
        p.setCargo(cargo);
        p.setAreaId(areaId);
        p.setAtivo(true);
        return p;
    }

    @Test
    void profissionalQueAtendeDuasAreasPodeSerAgendadoEmAmbas() {
        AreaServico psicologia = area(1, "PSICOLOGIA");
        AreaServico psicopedagogia = area(2, "PSICOPEDAGOGIA");
        Profissional ambas = profissional("Psicóloga e Psicopedagoga", 1L);

        assertTrue(AreaProfissionalRegra.atende(ambas, psicologia));
        assertTrue(AreaProfissionalRegra.atende(ambas, psicopedagogia));
    }

    @Test
    void cadastroSemAreaUsaOCargoSemConfundirPsicologiaComPsicopedagogia() {
        AreaServico psicologia = area(1, "PSICOLOGIA");
        AreaServico psicopedagogia = area(2, "PSICOPEDAGOGIA");
        Profissional psicopedagogo = profissional("Psicopedagogo(a)", null);

        assertFalse(AreaProfissionalRegra.atende(psicopedagogo, psicologia));
        assertTrue(AreaProfissionalRegra.atende(psicopedagogo, psicopedagogia));
        assertEquals(2L, AreaProfissionalRegra.inferirArea("Psicopedagogo(a)", List.of(psicologia, psicopedagogia))
                .orElseThrow().getId());
    }

    @Test
    void profissionalInativoNaoAtende() {
        Profissional inativo = profissional("Psicóloga", 1L);
        inativo.setAtivo(false);
        assertFalse(AreaProfissionalRegra.atende(inativo, area(1, "PSICOLOGIA")));
    }
}
