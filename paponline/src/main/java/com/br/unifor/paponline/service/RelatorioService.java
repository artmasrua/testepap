package com.br.unifor.paponline.service;

import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.dto.RelatorioResumoResponse;
import com.br.unifor.paponline.entidades.Aluno;
import com.br.unifor.paponline.entidades.AreaServico;
import com.br.unifor.paponline.entidades.Atendimento;
import com.br.unifor.paponline.entidades.Profissional;
import com.br.unifor.paponline.entidades.SolicitacaoAdaptacao;
import com.br.unifor.paponline.repository.AlunoRepository;
import com.br.unifor.paponline.repository.AreaServicoRepository;
import com.br.unifor.paponline.repository.AtendimentoRepository;
import com.br.unifor.paponline.repository.ProfissionalRepository;
import com.br.unifor.paponline.repository.SolicitacaoAdaptacaoRepository;
import com.br.unifor.paponline.util.PdfDocumento;
import com.br.unifor.paponline.util.PrazoSolicitacao;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

@Service
@RequiredArgsConstructor
public class RelatorioService {

    private final AtendimentoRepository atendimentoRepository;
    private final SolicitacaoAdaptacaoRepository solicitacaoRepository;
    private final AlunoRepository alunoRepository;
    private final ProfissionalRepository profissionalRepository;
    private final AreaServicoRepository areaRepository;

    private static final ZoneId FUSO_PAP = ZoneId.of("America/Fortaleza");
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Map<String, String> ROTULOS_STATUS = Map.ofEntries(
            Map.entry("AGENDADO", "Agendado"), Map.entry("REALIZADO", "Realizado"),
            Map.entry("CANCELADO", "Cancelado"), Map.entry("FALTA", "Falta"),
            Map.entry("ENVIADA", "Enviada"), Map.entry("EM_ANALISE", "Em análise"),
            Map.entry("DEFERIDA", "Deferida"), Map.entry("INDEFERIDA", "Indeferida"),
            Map.entry("PENDENTE_DOCUMENTACAO", "Pendente de documentação"),
            Map.entry("SEM_STATUS", "Sem status"));

    /** Filtros do RF31: período, área, status do atendimento e curso do estudante. */
    public record Filtro(LocalDate de, LocalDate ate, Long areaId, String status, String curso) {
        public Filtro {
            status = status == null || status.isBlank() ? null : status.trim().toUpperCase(Locale.ROOT);
            curso = curso == null || curso.isBlank() ? null : curso.trim();
        }
    }

    public RelatorioResumoResponse resumo(LocalDate de, LocalDate ate, Long areaId) {
        return resumo(new Filtro(de, ate, areaId, null, null));
    }

    public RelatorioResumoResponse resumo(Filtro filtro) {
        exigirAdministrador();
        Map<Long, String> cursoPorAluno = new HashMap<>();
        List<Atendimento> atendimentos = filtrarAtendimentos(filtro, cursoPorAluno);
        List<SolicitacaoAdaptacao> solicitacoes = filtrarSolicitacoes(filtro, cursoPorAluno);

        Map<String, Long> porStatus = new LinkedHashMap<>();
        Map<String, Long> porPeriodo = new LinkedHashMap<>();
        Map<Long, Long> porArea = new LinkedHashMap<>();
        Map<Long, Map<String, Long>> porProfissional = new LinkedHashMap<>();
        long faltas = 0;

        for (Atendimento atendimento : atendimentos) {
            String status = atendimento.getStatus() == null ? "SEM_STATUS" : atendimento.getStatus();
            porStatus.merge(status, 1L, Long::sum);
            if ("FALTA".equals(status)) faltas++;

            if (atendimento.getDataHoraInicio() != null) {
                String periodo = atendimento.getDataHoraInicio().format(DateTimeFormatter.ofPattern("yyyy-MM"));
                porPeriodo.merge(periodo, 1L, Long::sum);
            }
            if (atendimento.getAreaId() != null) {
                porArea.merge(atendimento.getAreaId(), 1L, Long::sum);
            }
            if (atendimento.getProfissionalId() != null) {
                porProfissional.computeIfAbsent(atendimento.getProfissionalId(), id -> new LinkedHashMap<>())
                        .merge(status, 1L, Long::sum);
            }
        }

        Map<String, Long> solicitacoesPorStatus = new LinkedHashMap<>();
        for (SolicitacaoAdaptacao solicitacao : solicitacoes) {
            String status = solicitacao.getStatus() == null ? "SEM_STATUS" : solicitacao.getStatus();
            solicitacoesPorStatus.merge(status, 1L, Long::sum);
        }

        List<RelatorioResumoResponse.ContagemArea> contagemAreas = porArea.entrySet().stream()
                .map(entry -> {
                    String nome = areaRepository.findById(entry.getKey())
                            .map(AreaServico::getNome)
                            .orElse("Área não informada");
                    return new RelatorioResumoResponse.ContagemArea(entry.getKey(), nome, entry.getValue());
                })
                .toList();

        List<RelatorioResumoResponse.ContagemProfissional> profissionais = profissionalRepository.findByAtivoTrue()
                .stream()
                .filter(p -> porProfissional.containsKey(p.getId()))
                .map(p -> {
                    Map<String, Long> status = porProfissional.get(p.getId());
                    long total = status.values().stream().mapToLong(Long::longValue).sum();
                    long faltasProfissional = status.getOrDefault("FALTA", 0L);
                    return new RelatorioResumoResponse.ContagemProfissional(
                            p.getId(), p.getNome(), total, faltasProfissional, status);
                })
                .toList();

        Map<String, Long> porCurso = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        garantirCursos(cursoPorAluno, atendimentos.stream().map(Atendimento::getAlunoId).toList());
        for (Atendimento atendimento : atendimentos) {
            porCurso.merge(cursoDe(atendimento.getAlunoId(), cursoPorAluno), 1L, Long::sum);
        }
        LocalDate hoje = LocalDate.now(FUSO_PAP);
        long atrasadas = solicitacoes.stream().filter(s -> PrazoSolicitacao.estaAtrasada(s, hoje)).count();

        return new RelatorioResumoResponse(
                porStatus,
                contagemAreas,
                porPeriodo,
                faltas,
                solicitacoesPorStatus,
                alunoRepository.findByAtivoTrue().size(),
                profissionalRepository.findByAtivoTrue().size(),
                profissionais,
                porCurso,
                atrasadas,
                cursosDisponiveis()
        );
    }

    /** Cursos cadastrados (para o filtro da tela). Não identifica estudantes. */
    private List<String> cursosDisponiveis() {
        Set<String> cursos = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Aluno aluno : alunoRepository.findByAtivoTrue()) {
            if (aluno.getCurso() != null && !aluno.getCurso().isBlank()
                    && !"ANONIMIZADO".equalsIgnoreCase(aluno.getCurso())) {
                cursos.add(aluno.getCurso().trim());
            }
        }
        return new ArrayList<>(cursos);
    }

    public String csvAtendimentos(LocalDate de, LocalDate ate, Long areaId) {
        return csvAtendimentos(new Filtro(de, ate, areaId, null, null));
    }

    public String csvAtendimentos(Filtro filtro) {
        exigirAdministrador();
        Map<String, Map<Long, Map<String, Long>>> agrupado = new LinkedHashMap<>();
        for (Atendimento atendimento : filtrarAtendimentos(filtro, new HashMap<>())) {
            String periodo = atendimento.getDataHoraInicio() == null
                    ? "SEM_PERIODO"
                    : atendimento.getDataHoraInicio().format(DateTimeFormatter.ofPattern("yyyy-MM"));
            Long area = atendimento.getAreaId();
            String status = atendimento.getStatus() == null ? "SEM_STATUS" : atendimento.getStatus();
            agrupado.computeIfAbsent(periodo, key -> new LinkedHashMap<>())
                    .computeIfAbsent(area == null ? -1L : area, key -> new LinkedHashMap<>())
                    .merge(status, 1L, Long::sum);
        }

        StringBuilder csv = new StringBuilder("periodo;area;status;quantidade\r\n");
        for (var periodoEntry : agrupado.entrySet()) {
            for (var areaEntry : periodoEntry.getValue().entrySet()) {
                String areaNome = areaEntry.getKey() == -1L
                        ? "SEM_AREA"
                        : areaRepository.findById(areaEntry.getKey()).map(AreaServico::getNome).orElse("SEM_AREA");
                for (var statusEntry : areaEntry.getValue().entrySet()) {
                    csv.append(escapar(periodoEntry.getKey())).append(';')
                            .append(escapar(areaNome)).append(';')
                            .append(escapar(statusEntry.getKey())).append(';')
                            .append(statusEntry.getValue()).append("\r\n");
                }
            }
        }
        return csv.toString();
    }

    private List<Atendimento> filtrarAtendimentos(Filtro filtro, Map<Long, String> cursoPorAluno) {
        LocalDateTime inicio = filtro.de() == null ? null : filtro.de().atStartOfDay();
        LocalDateTime fim = filtro.ate() == null ? null : filtro.ate().atTime(LocalTime.MAX);
        List<Atendimento> lista = atendimentoRepository.findAll().stream()
                .filter(a -> filtro.areaId() == null || Objects.equals(a.getAreaId(), filtro.areaId()))
                .filter(a -> inicio == null || (a.getDataHoraInicio() != null && !a.getDataHoraInicio().isBefore(inicio)))
                .filter(a -> fim == null || (a.getDataHoraInicio() != null && !a.getDataHoraInicio().isAfter(fim)))
                .filter(a -> filtro.status() == null || filtro.status().equals(a.getStatus()))
                .toList();
        if (filtro.curso() == null) return lista;
        garantirCursos(cursoPorAluno, lista.stream().map(Atendimento::getAlunoId).toList());
        return lista.stream()
                .filter(a -> filtro.curso().equalsIgnoreCase(cursoDe(a.getAlunoId(), cursoPorAluno)))
                .toList();
    }

    private List<SolicitacaoAdaptacao> filtrarSolicitacoes(Filtro filtro, Map<Long, String> cursoPorAluno) {
        LocalDateTime inicio = filtro.de() == null ? null : filtro.de().atStartOfDay();
        LocalDateTime fim = filtro.ate() == null ? null : filtro.ate().atTime(LocalTime.MAX);
        List<SolicitacaoAdaptacao> lista = solicitacaoRepository.findAll().stream()
                .filter(s -> filtro.areaId() == null || Objects.equals(s.getAreaId(), filtro.areaId()))
                .filter(s -> inicio == null || (s.getDataEnvio() != null && !s.getDataEnvio().isBefore(inicio)))
                .filter(s -> fim == null || (s.getDataEnvio() != null && !s.getDataEnvio().isAfter(fim)))
                .toList();
        if (filtro.curso() == null) return lista;
        garantirCursos(cursoPorAluno, lista.stream().map(SolicitacaoAdaptacao::getAlunoId).toList());
        return lista.stream()
                .filter(s -> filtro.curso().equalsIgnoreCase(cursoDe(s.getAlunoId(), cursoPorAluno)))
                .toList();
    }

    private void garantirCursos(Map<Long, String> cursoPorAluno, Collection<Long> alunoIds) {
        Set<Long> faltantes = new HashSet<>();
        for (Long id : alunoIds) {
            if (id != null && !cursoPorAluno.containsKey(id)) faltantes.add(id);
        }
        if (faltantes.isEmpty()) return;
        List<Aluno> alunos = alunoRepository.findAllById(faltantes);
        if (alunos != null) {
            for (Aluno aluno : alunos) {
                cursoPorAluno.put(aluno.getId(), aluno.getCurso());
            }
        }
    }

    private static String cursoDe(Long alunoId, Map<Long, String> cursoPorAluno) {
        String curso = alunoId == null ? null : cursoPorAluno.get(alunoId);
        if (curso == null || curso.isBlank() || "ANONIMIZADO".equalsIgnoreCase(curso)) return "Não informado";
        return curso.trim();
    }

    // ------------------------------------------------------------------ PDF (RF31)

    public byte[] pdf(Filtro filtro) {
        RelatorioResumoResponse r = resumo(filtro);
        PdfDocumento pdf = new PdfDocumento();
        LocalDateTime agora = LocalDateTime.now(FUSO_PAP);
        pdf.setRodape("PAP Online · Relatório gerencial agregado (RGN15) · gerado em "
                + agora.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));

        // Cabeçalho
        pdf.retangulo(0, PdfDocumento.ALTURA - 92, PdfDocumento.LARGURA, 92, PdfDocumento.NAVY);
        pdf.texto(PdfDocumento.MARGEM, PdfDocumento.ALTURA - 46, "Relatório gerencial do PAP", 20, true, PdfDocumento.BRANCO);
        pdf.texto(PdfDocumento.MARGEM, PdfDocumento.ALTURA - 66,
                "Programa de Apoio Psicopedagógico · Universidade de Fortaleza", 10, false,
                PdfDocumento.Cor.hex("#c9d6f2"));
        pdf.espaco(56);

        // Filtros aplicados
        pdf.secao("Filtros aplicados");
        String area = filtro.areaId() == null ? "Todas as áreas"
                : areaRepository.findById(filtro.areaId()).map(AreaServico::getNome).orElse("Área " + filtro.areaId());
        List<String[]> filtros = new ArrayList<>();
        filtros.add(new String[]{"Período", descreverPeriodo(filtro)});
        filtros.add(new String[]{"Área", area});
        filtros.add(new String[]{"Status do atendimento", filtro.status() == null ? "Todos" : rotulo(filtro.status())});
        filtros.add(new String[]{"Curso", filtro.curso() == null ? "Todos os cursos" : filtro.curso()});
        pdf.tabela(new String[]{"Filtro", "Valor"}, filtros, new float[]{1, 3}, null);

        // Indicadores
        long total = r.atendimentosPorStatus().values().stream().mapToLong(Long::longValue).sum();
        long realizados = r.atendimentosPorStatus().getOrDefault("REALIZADO", 0L);
        long encerrados = realizados + r.faltas();
        String comparecimento = encerrados == 0 ? "—"
                : String.format(Locale.ROOT, "%.0f%%", 100.0 * realizados / encerrados);
        long totalSolic = r.solicitacoesPorStatus().values().stream().mapToLong(Long::longValue).sum();
        pdf.secao("Indicadores do período");
        pdf.indicadores(new String[]{"Atendimentos", "Realizados", "Faltas", "Comparecimento"},
                new String[]{String.valueOf(total), String.valueOf(realizados), String.valueOf(r.faltas()), comparecimento});
        pdf.indicadores(new String[]{"Solicitações", "Atrasadas (> 5 dias úteis)", "Estudantes ativos", "Profissionais ativos"},
                new String[]{String.valueOf(totalSolic), String.valueOf(r.solicitacoesAtrasadas()),
                        String.valueOf(r.totalAlunosAtivos()), String.valueOf(r.totalProfissionaisAtivos())});

        // Distribuições
        pdf.secao("Atendimentos por status");
        barras(pdf, rotularChaves(r.atendimentosPorStatus()), PdfDocumento.AZUL);

        pdf.secao("Atendimentos por área");
        Map<String, Long> porArea = new LinkedHashMap<>();
        r.atendimentosPorArea().forEach(a -> porArea.put(a.nome(), a.quantidade()));
        barras(pdf, porArea, PdfDocumento.Cor.hex("#d55e00"));

        pdf.secao("Atendimentos por curso");
        barras(pdf, r.atendimentosPorCurso(), PdfDocumento.Cor.hex("#009e73"));

        pdf.secao("Atendimentos por mês");
        List<String[]> meses = new ArrayList<>();
        new TreeMap<>(r.atendimentosPorPeriodo()).forEach((mes, qtd) -> meses.add(new String[]{formatarMes(mes), String.valueOf(qtd)}));
        pdf.tabela(new String[]{"Mês", "Atendimentos"}, meses, new float[]{3, 1}, new boolean[]{false, true});

        pdf.secao("Resumo por profissional");
        List<String[]> profs = new ArrayList<>();
        for (RelatorioResumoResponse.ContagemProfissional p : r.profissionais()) {
            Map<String, Long> st = p.quantidadesPorStatus();
            long real = st.getOrDefault("REALIZADO", 0L);
            long enc = real + p.faltas();
            profs.add(new String[]{p.nome(), String.valueOf(p.quantidadeTotal()), String.valueOf(real),
                    String.valueOf(p.faltas()), String.valueOf(st.getOrDefault("CANCELADO", 0L)),
                    enc == 0 ? "—" : String.format(Locale.ROOT, "%.0f%%", 100.0 * real / enc)});
        }
        pdf.tabela(new String[]{"Profissional", "Total", "Realizados", "Faltas", "Cancelados", "Presença"},
                profs, new float[]{3.2f, 1, 1.1f, 1, 1.1f, 1.1f},
                new boolean[]{false, true, true, true, true, true});

        pdf.secao("Solicitações de adaptação por status");
        barras(pdf, rotularChaves(r.solicitacoesPorStatus()), PdfDocumento.Cor.hex("#7a4a00"));

        pdf.espaco(8);
        pdf.paragrafo("Este relatório contém apenas dados agregados e anonimizados (RGN15, LGPD e Resolução CFP nº 11/2018). "
                + "Nenhuma informação permite identificar estudantes individualmente e nenhum conteúdo clínico é exibido. "
                + "Para filtros muito restritivos (ex.: curso com poucos estudantes), interprete os números com cautela.",
                8.5f, PdfDocumento.CINZA);
        return pdf.gerar();
    }

    private void barras(PdfDocumento pdf, Map<String, Long> dados, PdfDocumento.Cor cor) {
        List<Map.Entry<String, Long>> ordenado = new ArrayList<>(dados.entrySet());
        ordenado.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        pdf.barras(ordenado.stream().map(Map.Entry::getKey).toList(),
                ordenado.stream().map(Map.Entry::getValue).toList(), cor);
    }

    private Map<String, Long> rotularChaves(Map<String, Long> origem) {
        Map<String, Long> rotulado = new LinkedHashMap<>();
        origem.forEach((k, v) -> rotulado.merge(rotulo(k), v, Long::sum));
        return rotulado;
    }

    private static String rotulo(String status) {
        return ROTULOS_STATUS.getOrDefault(status, status);
    }

    private static String descreverPeriodo(Filtro filtro) {
        if (filtro.de() == null && filtro.ate() == null) return "Todo o período";
        if (filtro.ate() == null) return "A partir de " + filtro.de().format(DATA_BR);
        if (filtro.de() == null) return "Até " + filtro.ate().format(DATA_BR);
        return filtro.de().format(DATA_BR) + " a " + filtro.ate().format(DATA_BR);
    }

    private static String formatarMes(String anoMes) {
        String[] nomes = {"janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto",
                "setembro", "outubro", "novembro", "dezembro"};
        try {
            int mes = Integer.parseInt(anoMes.substring(5, 7));
            return nomes[mes - 1] + "/" + anoMes.substring(0, 4);
        } catch (RuntimeException ex) {
            return anoMes;
        }
    }

    private void exigirAdministrador() {
        SessionContext.SessionInfo sessao = SessionContext.get();
        if (sessao == null || !"ADMIN".equals(sessao.perfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Somente administradores podem consultar relatórios.");
        }
    }

    private String escapar(String valor) {
        return "\"" + valor.replace("\"", "\"\"") + "\"";
    }
}
