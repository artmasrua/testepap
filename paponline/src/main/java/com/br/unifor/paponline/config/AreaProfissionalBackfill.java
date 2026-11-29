package com.br.unifor.paponline.config;

import com.br.unifor.paponline.entidades.AreaServico;
import com.br.unifor.paponline.entidades.Profissional;
import com.br.unifor.paponline.repository.AreaServicoRepository;
import com.br.unifor.paponline.repository.ProfissionalRepository;
import com.br.unifor.paponline.util.AreaProfissionalRegra;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Corrige cadastros antigos de profissionais criados sem área principal
 * (a tela da coordenação não enviava areaId). Executa uma vez na inicialização
 * e só preenche quando o cargo identifica a área sem ambiguidade de ordem.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AreaProfissionalBackfill {

    private final ProfissionalRepository profissionalRepository;
    private final AreaServicoRepository areaRepository;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void preencherAreasAusentes() {
        try {
            List<AreaServico> areas = areaRepository.findAll();
            if (areas.isEmpty()) return;
            int corrigidos = 0;
            for (Profissional profissional : profissionalRepository.findAll()) {
                if (profissional.getAreaId() != null) continue;
                var area = AreaProfissionalRegra.inferirArea(profissional.getCargo(), areas);
                if (area.isPresent()) {
                    profissional.setAreaId(area.get().getId());
                    profissionalRepository.save(profissional);
                    corrigidos++;
                }
            }
            if (corrigidos > 0) {
                log.info("{} profissional(is) sem área principal tiveram a área deduzida pelo cargo.", corrigidos);
            }
        } catch (RuntimeException ex) {
            log.warn("Não foi possível revisar as áreas dos profissionais: {}", ex.getClass().getSimpleName());
        }
    }
}
