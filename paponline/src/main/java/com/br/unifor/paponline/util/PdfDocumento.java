package com.br.unifor.paponline.util;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Gerador de PDF minimalista, sem dependências externas.
 *
 * Usa as fontes padrão Helvetica/Helvetica-Bold (presentes em todo leitor de PDF)
 * com codificação WinAnsi, o que cobre os acentos do português. Suporta títulos,
 * parágrafos com quebra automática, tabelas, barras horizontais e rodapé com
 * numeração de páginas. Suficiente para relatórios gerenciais agregados (RF31).
 */
public class PdfDocumento {

    public static final float LARGURA = 595.28f;   // A4
    public static final float ALTURA = 841.89f;
    public static final float MARGEM = 48f;

    private static final Charset WIN_ANSI = Charset.forName("windows-1252");

    /** Larguras AFM da Helvetica para ASCII 32..126 (unidades de 1/1000 do tamanho da fonte). */
    private static final int[] LARGURAS = {
            278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278,
            556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
            1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778,
            667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
            333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556,
            556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584
    };

    public record Cor(float r, float g, float b) {
        public static Cor hex(String hex) {
            String h = hex.startsWith("#") ? hex.substring(1) : hex;
            return new Cor(Integer.parseInt(h.substring(0, 2), 16) / 255f,
                    Integer.parseInt(h.substring(2, 4), 16) / 255f,
                    Integer.parseInt(h.substring(4, 6), 16) / 255f);
        }
    }

    public static final Cor NAVY = Cor.hex("#0b1c43");
    public static final Cor AZUL = Cor.hex("#0067a3");
    public static final Cor TEXTO = Cor.hex("#2b3650");
    public static final Cor CINZA = Cor.hex("#6a7891");
    public static final Cor LINHA = Cor.hex("#d9e1ee");
    public static final Cor FUNDO = Cor.hex("#f3f6fb");
    public static final Cor BRANCO = new Cor(1, 1, 1);

    private final List<StringBuilder> paginas = new ArrayList<>();
    private StringBuilder atual;
    private float y;
    private String rodapeEsquerda = "";

    public PdfDocumento() {
        novaPagina();
    }

    public void setRodape(String texto) {
        this.rodapeEsquerda = texto == null ? "" : texto;
    }

    public float getY() {
        return y;
    }

    public float larguraUtil() {
        return LARGURA - 2 * MARGEM;
    }

    public void novaPagina() {
        atual = new StringBuilder();
        paginas.add(atual);
        y = ALTURA - MARGEM;
    }

    /** Garante espaço vertical; se não houver, abre nova página. */
    public void garantirEspaco(float altura) {
        if (y - altura < MARGEM + 24) {
            novaPagina();
        }
    }

    public void espaco(float altura) {
        y -= altura;
    }

    // ------------------------------------------------------------ primitivas

    public void retangulo(float x, float yBase, float largura, float altura, Cor preenchimento) {
        atual.append(cor(preenchimento, false))
                .append(fmt(x)).append(' ').append(fmt(yBase)).append(' ')
                .append(fmt(largura)).append(' ').append(fmt(altura)).append(" re f\n");
    }

    public void linha(float x1, float y1, float x2, float y2, Cor c, float espessura) {
        atual.append(cor(c, true)).append(fmt(espessura)).append(" w ")
                .append(fmt(x1)).append(' ').append(fmt(y1)).append(" m ")
                .append(fmt(x2)).append(' ').append(fmt(y2)).append(" l S\n");
    }

    public void texto(float x, float yBase, String texto, float tamanho, boolean negrito, Cor c) {
        if (texto == null || texto.isEmpty()) return;
        atual.append("BT ").append(cor(c, false))
                .append(negrito ? "/F2 " : "/F1 ").append(fmt(tamanho)).append(" Tf ")
                .append(fmt(x)).append(' ').append(fmt(yBase)).append(" Td (")
                .append(escapar(texto)).append(") Tj ET\n");
    }

    public void textoDireita(float xDireita, float yBase, String texto, float tamanho, boolean negrito, Cor c) {
        texto(xDireita - largura(texto, tamanho, negrito), yBase, texto, tamanho, negrito, c);
    }

    public static float largura(String texto, float tamanho, boolean negrito) {
        if (texto == null) return 0;
        float total = 0;
        for (char ch : texto.toCharArray()) {
            char base = semAcento(ch);
            int w = (base >= 32 && base <= 126) ? LARGURAS[base - 32] : 556;
            total += w;
        }
        return total * tamanho / 1000f * (negrito ? 1.06f : 1f);
    }

    // ------------------------------------------------------------ alto nível

    public void titulo(String texto, float tamanho) {
        garantirEspaco(tamanho + 8);
        y -= tamanho;
        texto(MARGEM, y, texto, tamanho, true, NAVY);
        y -= 8;
    }

    public void secao(String texto) {
        // Reserva espaço para o título + algumas linhas, evitando título "órfão" no fim da página.
        garantirEspaco(96);
        y -= 18;
        texto(MARGEM, y, texto, 12.5f, true, NAVY);
        y -= 6;
        linha(MARGEM, y, LARGURA - MARGEM, y, LINHA, 0.8f);
        y -= 10;
    }

    public void paragrafo(String texto, float tamanho, Cor c) {
        for (String linha : quebrarLinhas(texto, larguraUtil(), tamanho, false)) {
            garantirEspaco(tamanho + 4);
            y -= tamanho + 3;
            texto(MARGEM, y, linha, tamanho, false, c);
        }
        y -= 4;
    }

    /** Tabela simples. Colunas numéricas (alinharDireita[i]) ficam alinhadas à direita. */
    public void tabela(String[] cabecalho, List<String[]> linhas, float[] proporcoes, boolean[] alinharDireita) {
        float largura = larguraUtil();
        float[] larguras = new float[proporcoes.length];
        float soma = 0;
        for (float p : proporcoes) soma += p;
        for (int i = 0; i < proporcoes.length; i++) larguras[i] = largura * proporcoes[i] / soma;
        float alturaLinha = 18f;

        garantirEspaco(alturaLinha * 2);
        desenharLinhaTabela(cabecalho, larguras, alinharDireita, alturaLinha, true, false);
        boolean alternada = false;
        if (linhas.isEmpty()) {
            garantirEspaco(alturaLinha);
            y -= alturaLinha;
            texto(MARGEM + 6, y + 5.5f, "Sem dados para os filtros selecionados.", 9f, false, CINZA);
        }
        for (String[] linha : linhas) {
            if (y - alturaLinha < MARGEM + 24) {
                novaPagina();
                desenharLinhaTabela(cabecalho, larguras, alinharDireita, alturaLinha, true, false);
            }
            desenharLinhaTabela(linha, larguras, alinharDireita, alturaLinha, false, alternada);
            alternada = !alternada;
        }
        linha(MARGEM, y, MARGEM + largura, y, LINHA, 0.8f);
        y -= 6;
    }

    private void desenharLinhaTabela(String[] celulas, float[] larguras, boolean[] direita, float altura,
                                     boolean cabecalho, boolean alternada) {
        y -= altura;
        float largura = larguraUtil();
        if (cabecalho) {
            retangulo(MARGEM, y, largura, altura, NAVY);
        } else if (alternada) {
            retangulo(MARGEM, y, largura, altura, FUNDO);
        }
        float x = MARGEM;
        for (int i = 0; i < larguras.length; i++) {
            String valor = i < celulas.length && celulas[i] != null ? celulas[i] : "";
            float tamanho = 9f;
            valor = truncar(valor, larguras[i] - 12, tamanho, cabecalho);
            Cor c = cabecalho ? BRANCO : TEXTO;
            if (direita != null && i < direita.length && direita[i]) {
                textoDireita(x + larguras[i] - 6, y + 5.5f, valor, tamanho, cabecalho, c);
            } else {
                texto(x + 6, y + 5.5f, valor, tamanho, cabecalho, c);
            }
            x += larguras[i];
        }
    }

    /** Barras horizontais proporcionais (rótulo · barra · valor). */
    public void barras(List<String> rotulos, List<Long> valores, Cor cor) {
        long max = 1;
        for (Long v : valores) if (v != null && v > max) max = v;
        float larguraRotulo = 150f;
        float larguraValor = 50f;
        float larguraBarra = larguraUtil() - larguraRotulo - larguraValor;
        if (rotulos.isEmpty()) {
            paragrafo("Sem dados para os filtros selecionados.", 9f, CINZA);
            return;
        }
        for (int i = 0; i < rotulos.size(); i++) {
            garantirEspaco(18);
            y -= 16;
            long valor = valores.get(i) == null ? 0 : valores.get(i);
            texto(MARGEM, y + 3, truncar(rotulos.get(i), larguraRotulo - 8, 9f, false), 9f, false, TEXTO);
            retangulo(MARGEM + larguraRotulo, y + 1, larguraBarra, 10, FUNDO);
            float w = Math.max(valor > 0 ? 2f : 0f, larguraBarra * valor / (float) max);
            if (w > 0) retangulo(MARGEM + larguraRotulo, y + 1, w, 10, cor);
            textoDireita(LARGURA - MARGEM, y + 3, String.valueOf(valor), 9f, true, TEXTO);
        }
        y -= 6;
    }

    /** Linha de "cartões" de indicadores (KPIs). */
    public void indicadores(String[] rotulos, String[] valores) {
        int n = rotulos.length;
        float gap = 8f;
        float largura = (larguraUtil() - gap * (n - 1)) / n;
        float altura = 50f;
        garantirEspaco(altura + 8);
        y -= altura;
        for (int i = 0; i < n; i++) {
            float x = MARGEM + i * (largura + gap);
            retangulo(x, y, largura, altura, FUNDO);
            retangulo(x, y, 3, altura, AZUL);
            texto(x + 10, y + altura - 16, truncar(rotulos[i], largura - 16, 8f, false), 8f, false, CINZA);
            texto(x + 10, y + 12, truncar(valores[i], largura - 16, 17f, true), 17f, true, NAVY);
        }
        y -= 10;
    }

    // ------------------------------------------------------------ finalização

    public byte[] gerar() {
        int total = paginas.size();
        for (int i = 0; i < total; i++) {
            StringBuilder pg = paginas.get(i);
            float yr = MARGEM - 20;
            pg.append(cor(LINHA, true)).append("0.6 w ")
                    .append(fmt(MARGEM)).append(' ').append(fmt(yr + 12)).append(" m ")
                    .append(fmt(LARGURA - MARGEM)).append(' ').append(fmt(yr + 12)).append(" l S\n");
            atual = pg;
            texto(MARGEM, yr, truncar(rodapeEsquerda, larguraUtil() - 90, 7.5f, false), 7.5f, false, CINZA);
            textoDireita(LARGURA - MARGEM, yr, "Página " + (i + 1) + " de " + total, 7.5f, false, CINZA);
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        escrever(out, "%PDF-1.4\n%âãÏÓ\n");

        int nPaginas = paginas.size();
        // 1 catalog, 2 pages, 3 F1, 4 F2, depois (page, content) por página, por fim info
        int primeiroObjPagina = 5;
        int objInfo = primeiroObjPagina + nPaginas * 2;

        offsets.add(out.size());
        escrever(out, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < nPaginas; i++) kids.append(primeiroObjPagina + i * 2).append(" 0 R ");
        offsets.add(out.size());
        escrever(out, "2 0 obj\n<< /Type /Pages /Kids [" + kids + "] /Count " + nPaginas + " >>\nendobj\n");

        offsets.add(out.size());
        escrever(out, "3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n");
        offsets.add(out.size());
        escrever(out, "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>\nendobj\n");

        for (int i = 0; i < nPaginas; i++) {
            int objPagina = primeiroObjPagina + i * 2;
            int objConteudo = objPagina + 1;
            offsets.add(out.size());
            escrever(out, objPagina + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "
                    + fmt(LARGURA) + " " + fmt(ALTURA) + "] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents "
                    + objConteudo + " 0 R >>\nendobj\n");
            byte[] conteudo = paginas.get(i).toString().getBytes(WIN_ANSI);
            offsets.add(out.size());
            escrever(out, objConteudo + " 0 obj\n<< /Length " + conteudo.length + " >>\nstream\n");
            out.writeBytes(conteudo);
            escrever(out, "\nendstream\nendobj\n");
        }

        offsets.add(out.size());
        out.writeBytes((objInfo + " 0 obj\n<< /Title (" + escapar("PAP Online - Relatório gerencial")
                + ") /Producer (PAP Online) >>\nendobj\n").getBytes(WIN_ANSI));

        int inicioXref = out.size();
        StringBuilder xref = new StringBuilder();
        xref.append("xref\n0 ").append(offsets.size() + 1).append("\n0000000000 65535 f \n");
        for (int off : offsets) xref.append(String.format(Locale.ROOT, "%010d 00000 n \n", off));
        xref.append("trailer\n<< /Size ").append(offsets.size() + 1)
                .append(" /Root 1 0 R /Info ").append(objInfo).append(" 0 R >>\nstartxref\n")
                .append(inicioXref).append("\n%%EOF\n");
        escrever(out, xref.toString());
        return out.toByteArray();
    }

    // ------------------------------------------------------------ utilitários

    public static List<String> quebrarLinhas(String texto, float larguraMax, float tamanho, boolean negrito) {
        List<String> linhas = new ArrayList<>();
        if (texto == null || texto.isBlank()) return linhas;
        for (String paragrafo : texto.split("\n")) {
            StringBuilder linha = new StringBuilder();
            for (String palavra : paragrafo.split(" ")) {
                String tentativa = linha.isEmpty() ? palavra : linha + " " + palavra;
                if (largura(tentativa, tamanho, negrito) <= larguraMax || linha.isEmpty()) {
                    linha.setLength(0);
                    linha.append(tentativa);
                } else {
                    linhas.add(linha.toString());
                    linha.setLength(0);
                    linha.append(palavra);
                }
            }
            linhas.add(linha.toString());
        }
        return linhas;
    }

    static String truncar(String texto, float larguraMax, float tamanho, boolean negrito) {
        if (texto == null) return "";
        if (largura(texto, tamanho, negrito) <= larguraMax) return texto;
        String t = texto;
        while (t.length() > 1 && largura(t + "...", tamanho, negrito) > larguraMax) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }

    private static char semAcento(char ch) {
        String base = java.text.Normalizer.normalize(String.valueOf(ch), java.text.Normalizer.Form.NFD);
        return base.isEmpty() ? ch : base.charAt(0);
    }

    static String escapar(String texto) {
        StringBuilder sb = new StringBuilder();
        for (char ch : texto.toCharArray()) {
            switch (ch) {
                case '(' -> sb.append("\\(");
                case ')' -> sb.append("\\)");
                case '\\' -> sb.append("\\\\");
                case '\n', '\r', '\t' -> sb.append(' ');
                default -> {
                    // Caracteres fora do WinAnsi viram '?' para não corromper o fluxo.
                    if (WIN_ANSI.newEncoder().canEncode(ch)) sb.append(ch);
                    else sb.append('?');
                }
            }
        }
        return sb.toString();
    }

    private static String cor(Cor c, boolean contorno) {
        return fmt(c.r()) + " " + fmt(c.g()) + " " + fmt(c.b()) + (contorno ? " RG " : " rg ");
    }

    private static String fmt(float v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static void escrever(ByteArrayOutputStream out, String texto) {
        out.writeBytes(texto.getBytes(StandardCharsets.ISO_8859_1));
    }
}
