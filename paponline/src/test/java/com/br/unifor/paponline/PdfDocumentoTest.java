package com.br.unifor.paponline;

import com.br.unifor.paponline.util.PdfDocumento;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PdfDocumentoTest {

    @Test
    void geraPdfValidoComVariasPaginasEAcentos() {
        PdfDocumento pdf = new PdfDocumento();
        pdf.titulo("Relatório gerencial", 18);
        List<String[]> linhas = new ArrayList<>();
        for (int i = 0; i < 80; i++) linhas.add(new String[]{"Profissional " + i, String.valueOf(i)});
        pdf.tabela(new String[]{"Nome", "Total"}, linhas, new float[]{3, 1}, new boolean[]{false, true});

        byte[] bytes = pdf.gerar();
        String conteudo = new String(bytes, StandardCharsets.ISO_8859_1);

        assertTrue(conteudo.startsWith("%PDF-1.4"));
        assertTrue(conteudo.trim().endsWith("%%EOF"));
        assertTrue(conteudo.contains("/Count 2") || conteudo.contains("/Count 3"), "tabela longa deve quebrar página");
        assertTrue(conteudo.contains("Relatório"), "acentos devem ser gravados em WinAnsi");
    }

    @Test
    void quebraDeLinhaRespeitaLarguraDisponivel() {
        List<String> linhas = PdfDocumento.quebrarLinhas(
                "Este relatório contém apenas dados agregados e anonimizados conforme a LGPD.", 120, 10, false);
        assertTrue(linhas.size() > 1);
        for (String linha : linhas) {
            assertTrue(PdfDocumento.largura(linha, 10, false) <= 120 || !linha.contains(" "));
        }
    }
}
