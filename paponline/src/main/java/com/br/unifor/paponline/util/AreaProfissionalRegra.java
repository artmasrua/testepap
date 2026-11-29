package com.br.unifor.paponline.util;

import com.br.unifor.paponline.entidades.AreaServico;
import com.br.unifor.paponline.entidades.Profissional;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Regra única para decidir se um profissional atende uma área de serviço.
 *
 * Antes, a tela de agendamento filtrava pelo cargo ("Psicóloga e Psicopedagoga")
 * enquanto o backend só aceitava o areaId principal. Profissionais cadastrados pela
 * coordenação sem área, ou que atendem duas áreas, apareciam na tela mas o
 * agendamento era recusado com "O profissional não atende na área selecionada".
 * O mesmo critério está replicado em static/js/profissionais-filter.js.
 */
public final class AreaProfissionalRegra {

    private AreaProfissionalRegra() {
    }

    public static boolean atende(Profissional profissional, AreaServico area) {
        if (profissional == null || area == null) return false;
        if (Boolean.FALSE.equals(profissional.getAtivo())) return false;
        if (area.getId() != null && Objects.equals(area.getId(), profissional.getAreaId())) return true;
        return cargoMencionaArea(profissional.getCargo(), area.getNome());
    }

    public static boolean cargoMencionaArea(String cargo, String nomeArea) {
        String cargoNormalizado = normalizar(cargo);
        String area = normalizar(nomeArea);
        if (cargoNormalizado.isEmpty() || area.isEmpty()) return false;
        if ("PSICOLOGIA".equals(area)) {
            // "PSICOLOG" não aparece em "PSICOPEDAGOG", então não há falso positivo.
            return cargoNormalizado.contains("PSICOLOG");
        }
        if ("PSICOPEDAGOGIA".equals(area)) {
            return cargoNormalizado.contains("PSICOPEDAGOG");
        }
        String radical = radical(area);
        return radical.length() >= 4 && cargoNormalizado.contains(radical);
    }

    /** Primeira área cujo nome é citado no cargo — usada quando o cadastro não informa areaId. */
    public static Optional<AreaServico> inferirArea(String cargo, Collection<AreaServico> areas) {
        if (areas == null) return Optional.empty();
        return areas.stream().filter(area -> cargoMencionaArea(cargo, area.getNome())).findFirst();
    }

    static String radical(String areaNormalizada) {
        if (areaNormalizada.length() > 6 && areaNormalizada.endsWith("IA")) {
            return areaNormalizada.substring(0, areaNormalizada.length() - 2);
        }
        if (areaNormalizada.length() > 6 && (areaNormalizada.endsWith("A") || areaNormalizada.endsWith("O"))) {
            return areaNormalizada.substring(0, areaNormalizada.length() - 1);
        }
        return areaNormalizada;
    }

    public static String normalizar(String valor) {
        if (valor == null) return "";
        return Normalizer.normalize(valor, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ")
                .trim()
                .toUpperCase(Locale.ROOT);
    }
}
