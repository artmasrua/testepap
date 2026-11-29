package com.br.unifor.paponline.service;

import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.entidades.Administrador;
import com.br.unifor.paponline.entidades.Profissional;
import com.br.unifor.paponline.entidades.SolicitacaoAdaptacao;
import com.br.unifor.paponline.repository.AdministradorRepository;
import com.br.unifor.paponline.repository.ProfissionalRepository;
import com.br.unifor.paponline.repository.SolicitacaoAdaptacaoRepository;
import com.br.unifor.paponline.util.PrazoSolicitacao;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * RGN13: identifica e sinaliza automaticamente as solicitações de adaptação que passaram
 * do prazo de 5 dias úteis sem análise concluída.
 *  - a solicitação passa a ser exibida com o selo "Atrasada" (campo calculado);
 *  - uma única notificação é enviada ao responsável (ou aos profissionais da área) e à coordenação.
 * A coordenação recebe apenas protocolo e prazo, nunca o conteúdo (RGN06).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SinalizacaoAtrasoService {

    private static final ZoneId FUSO_PAP = ZoneId.of("America/Fortaleza");

    private final SolicitacaoAdaptacaoRepository repository;
    private final ProfissionalRepository profissionalRepository;
    private final AdministradorRepository administradorRepository;
    private final NotificacaoService notificacaoService;

    /** Executa a cada hora (minuto 10) no fuso do PAP. */
    @Scheduled(cron = "0 10 * * * *", zone = "America/Fortaleza")
    @Transactional
    public void sinalizarAtrasos() {
        int total = sinalizarAtrasos(LocalDate.now(FUSO_PAP));
        if (total > 0) {
            log.info("[RGN13] {} solicitação(ões) sinalizada(s) como atrasada(s).", total);
        }
    }

    @Transactional
    public int sinalizarAtrasos(LocalDate hoje) {
        int sinalizadas = 0;
        List<Administrador> admins = administradorRepository.findAll().stream()
                .filter(a -> !Boolean.FALSE.equals(a.getAtivo())).toList();
        for (SolicitacaoAdaptacao s : repository.findAll()) {
            if (!PrazoSolicitacao.estaAtrasada(s, hoje) || s.getAtrasoNotificadoEm() != null) continue;

            long dias = ChronoUnit.DAYS.between(s.getPrazoParecer(), hoje);
            String titulo = "Solicitação de adaptação atrasada";
            String mensagem = "A solicitação " + s.getProtocolo() + " ultrapassou o prazo de "
                    + PrazoSolicitacao.DIAS_UTEIS + " dias úteis para análise (venceu há " + dias
                    + (dias == 1 ? " dia" : " dias") + ").";

            for (Long destinatario : destinatariosProfissionais(s)) {
                notificacaoService.criar(destinatario, titulo, mensagem, "SOLICITACAO_ATRASADA", s.getId());
            }
            for (Administrador admin : admins) {
                notificacaoService.criar(admin.getId(), titulo, mensagem, "SOLICITACAO_ATRASADA", null);
            }
            s.setAtrasoNotificadoEm(LocalDateTime.now(FUSO_PAP));
            repository.save(s);
            sinalizadas++;
        }
        return sinalizadas;
    }

    /** Resumo sem conteúdo (protocolos não são expostos), para o painel da coordenação. */
    public Map<String, Object> resumo() {
        SessionContext.SessionInfo sessao = SessionContext.get();
        if (sessao == null || sessao.userId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sessão expirada.");
        }
        if ("ALUNO".equals(sessao.perfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Perfil sem acesso a este indicador.");
        }
        LocalDate hoje = LocalDate.now(FUSO_PAP);
        List<SolicitacaoAdaptacao> todas = repository.findAll();
        List<SolicitacaoAdaptacao> atrasadas = todas.stream()
                .filter(s -> PrazoSolicitacao.estaAtrasada(s, hoje)).toList();
        long pendentes = todas.stream()
                .filter(s -> PrazoSolicitacao.STATUS_AGUARDANDO_PAP.contains(s.getStatus())).count();
        long maiorAtraso = atrasadas.stream()
                .mapToLong(s -> ChronoUnit.DAYS.between(s.getPrazoParecer(), hoje)).max().orElse(0);
        return Map.of(
                "aguardandoAnalise", pendentes,
                "atrasadas", (long) atrasadas.size(),
                "maiorAtrasoDias", maiorAtraso,
                "prazoDiasUteis", PrazoSolicitacao.DIAS_UTEIS);
    }

    private Set<Long> destinatariosProfissionais(SolicitacaoAdaptacao s) {
        Set<Long> ids = new LinkedHashSet<>();
        if (s.getProfissionalId() != null) {
            ids.add(s.getProfissionalId());
            return ids;
        }
        for (Profissional p : profissionalRepository.findByAtivoTrue()) {
            if (s.getAreaId() == null || Objects.equals(s.getAreaId(), p.getAreaId())) {
                ids.add(p.getId());
            }
        }
        return ids;
    }
}
