package com.br.unifor.paponline.service;

import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.dto.DataBloqueadaRequest;
import com.br.unifor.paponline.dto.DataBloqueadaResponse;
import com.br.unifor.paponline.entidades.DataBloqueada;
import com.br.unifor.paponline.entidades.HorarioDisponivel;
import com.br.unifor.paponline.repository.AtendimentoRepository;
import com.br.unifor.paponline.repository.DataBloqueadaRepository;
import com.br.unifor.paponline.repository.HorarioDisponivelRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Calendário acadêmico (RGN16): feriados, recessos e pontos facultativos bloqueiam
 * automaticamente a agenda do PAP e não contam como dias úteis (RGN13).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CalendarioAcademicoService {

    public static final String PREFIXO_MOTIVO = "Calendário acadêmico: ";
    private static final ZoneId FUSO_PAP = ZoneId.of("America/Fortaleza");
    private static final Set<String> TIPOS = Set.of("FERIADO", "RECESSO", "PONTO_FACULTATIVO", "OUTRO");

    private final DataBloqueadaRepository repository;
    private final HorarioDisponivelRepository horarioRepository;
    private final AtendimentoRepository atendimentoRepository;

    public List<DataBloqueadaResponse> listar(Integer ano) {
        return repository.findAllByOrderByDataInicioAsc().stream()
                .filter(d -> ano == null || d.getDataInicio().getYear() == ano || d.getDataFim().getYear() == ano)
                .map(DataBloqueadaResponse::from)
                .toList();
    }

    /** Verdadeiro se a data cai em feriado/recesso cadastrado. */
    public boolean estaBloqueada(LocalDate data) {
        return motivoBloqueio(data).isPresent();
    }

    public Optional<String> motivoBloqueio(LocalDate data) {
        if (data == null) return Optional.empty();
        try {
            return repository.findByDataInicioLessThanEqualAndDataFimGreaterThanEqual(data, data).stream()
                    .findFirst()
                    .map(DataBloqueada::getDescricao);
        } catch (RuntimeException ex) {
            // Falha ao consultar o calendário não deve derrubar o agendamento inteiro.
            log.warn("Não foi possível consultar o calendário acadêmico: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** Lança 400 se a data estiver bloqueada pelo calendário acadêmico. */
    public void exigirDataLivre(LocalDate data) {
        motivoBloqueio(data).ifPresent(motivo -> {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Data indisponível no calendário acadêmico: " + motivo + ".");
        });
    }

    @Transactional
    public DataBloqueadaResponse criar(DataBloqueadaRequest req) {
        exigirAdministrador();
        DataBloqueada d = new DataBloqueada();
        aplicar(d, req);
        d.setCriadoEm(LocalDateTime.now(FUSO_PAP));
        DataBloqueada salva = repository.save(d);
        return DataBloqueadaResponse.from(salva, bloquearHorarios(salva), contarAtendimentosAfetados(salva));
    }

    @Transactional
    public DataBloqueadaResponse atualizar(Long id, DataBloqueadaRequest req) {
        exigirAdministrador();
        DataBloqueada d = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Data não encontrada."));
        liberarHorarios(d);
        aplicar(d, req);
        DataBloqueada salva = repository.save(d);
        return DataBloqueadaResponse.from(salva, bloquearHorarios(salva), contarAtendimentosAfetados(salva));
    }

    @Transactional
    public void excluir(Long id) {
        exigirAdministrador();
        DataBloqueada d = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Data não encontrada."));
        repository.delete(d);
        liberarHorarios(d);
    }

    /** Popula o calendário com os feriados de 2026/2027 se ele ainda estiver vazio. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void carregarCalendarioPadrao() {
        try {
            if (repository.count() > 0) return;
            for (Object[] item : CalendarioPadraoUnifor.DATAS) {
                DataBloqueada d = new DataBloqueada();
                d.setDataInicio((LocalDate) item[0]);
                d.setDataFim((LocalDate) item[1]);
                d.setDescricao((String) item[2]);
                d.setTipo((String) item[3]);
                d.setCriadoEm(LocalDateTime.now(FUSO_PAP));
                repository.save(d);
            }
            log.info("Calendário acadêmico inicial carregado ({} datas).", CalendarioPadraoUnifor.DATAS.length);
        } catch (RuntimeException ex) {
            log.warn("Não foi possível carregar o calendário acadêmico padrão: {}", ex.getClass().getSimpleName());
        }
    }

    // ------------------------------------------------------------------ helpers

    private int bloquearHorarios(DataBloqueada d) {
        int total = 0;
        for (HorarioDisponivel h : horarioRepository.findByDataBetween(d.getDataInicio(), d.getDataFim())) {
            if (Boolean.TRUE.equals(h.getDisponivel()) && !Boolean.TRUE.equals(h.getBloqueado())) {
                h.setBloqueado(true);
                h.setMotivoBloqueio(PREFIXO_MOTIVO + d.getDescricao());
                horarioRepository.save(h);
                total++;
            }
        }
        return total;
    }

    private void liberarHorarios(DataBloqueada d) {
        for (HorarioDisponivel h : horarioRepository.findByDataBetween(d.getDataInicio(), d.getDataFim())) {
            String motivo = h.getMotivoBloqueio();
            if (Boolean.TRUE.equals(h.getBloqueado()) && motivo != null && motivo.startsWith(PREFIXO_MOTIVO)) {
                h.setBloqueado(false);
                h.setMotivoBloqueio(null);
                horarioRepository.save(h);
            }
        }
    }

    private int contarAtendimentosAfetados(DataBloqueada d) {
        return atendimentoRepository.findByStatusInAndDataHoraInicioBetween(List.of("AGENDADO"),
                d.getDataInicio().atStartOfDay(), d.getDataFim().atTime(LocalTime.MAX)).size();
    }

    private void aplicar(DataBloqueada d, DataBloqueadaRequest req) {
        if (req == null || req.dataInicio() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe a data inicial.");
        }
        LocalDate fim = req.dataFim() == null ? req.dataInicio() : req.dataFim();
        if (fim.isBefore(req.dataInicio())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data final deve ser igual ou posterior à inicial.");
        }
        if (req.dataInicio().plusDays(120).isBefore(fim)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O intervalo não pode passar de 120 dias.");
        }
        String descricao = req.descricao() == null ? "" : req.descricao().trim();
        if (descricao.isEmpty() || descricao.length() > 160) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe uma descrição de até 160 caracteres.");
        }
        String tipo = req.tipo() == null ? "FERIADO" : req.tipo().trim().toUpperCase(Locale.ROOT);
        if (!TIPOS.contains(tipo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo inválido. Use FERIADO, RECESSO, PONTO_FACULTATIVO ou OUTRO.");
        }
        d.setDataInicio(req.dataInicio());
        d.setDataFim(fim);
        d.setDescricao(descricao);
        d.setTipo(tipo);
    }

    private void exigirAdministrador() {
        SessionContext.SessionInfo sessao = SessionContext.get();
        if (sessao == null || !"ADMIN".equals(sessao.perfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Somente a coordenação pode alterar o calendário acadêmico.");
        }
    }
}
