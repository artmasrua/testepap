package com.br.unifor.paponline.service;

import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.dto.ProntuarioPacienteResponse;
import com.br.unifor.paponline.dto.RegistroAtendimentoRequest;
import com.br.unifor.paponline.dto.RegistroAtendimentoResponse;
import com.br.unifor.paponline.entidades.Aluno;
import com.br.unifor.paponline.entidades.Atendimento;
import com.br.unifor.paponline.entidades.RegistroAtendimento;
import com.br.unifor.paponline.repository.AlunoRepository;
import com.br.unifor.paponline.repository.AtendimentoRepository;
import com.br.unifor.paponline.repository.ProfissionalRepository;
import com.br.unifor.paponline.repository.RegistroAtendimentoRepository;
import com.br.unifor.paponline.util.CriptografiaClinica;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Registro clínico do atendimento (RF28) e histórico com prontuário (RF29).
 *
 * Confidencialidade (RGN06 / Resolução CFP nº 11/2018):
 *  - somente o profissional responsável pelo atendimento grava e consulta o conteúdo;
 *  - coordenação (ADMIN) e estudante não têm acesso ao conteúdo clínico;
 *  - toda gravação/consulta é registrada na trilha de auditoria.
 * Imutabilidade (RGN14): o registro só pode ser feito após o atendimento REALIZADO e
 * não pode ser editado; correções são novos registros anexados ao original.
 */
@Service
@RequiredArgsConstructor
public class RegistroAtendimentoService {

    private static final ZoneId FUSO_PAP = ZoneId.of("America/Fortaleza");
    private static final int LIMITE_CAMPO = 4000;
    private static final String REALIZADO = "REALIZADO";

    private final RegistroAtendimentoRepository repository;
    private final AtendimentoRepository atendimentoRepository;
    private final AlunoRepository alunoRepository;
    private final ProfissionalRepository profissionalRepository;
    private final AuditoriaAtendimentoService auditoriaService;

    @Transactional
    public RegistroAtendimentoResponse registrar(Long atendimentoId, RegistroAtendimentoRequest req) {
        Long profissionalId = exigirProfissional();
        Atendimento atendimento = buscarAtendimentoDoProfissional(atendimentoId, profissionalId);
        if (!REALIZADO.equals(atendimento.getStatus())) {
            throw erro(HttpStatus.CONFLICT,
                    "Finalize o atendimento (status REALIZADO) antes de registrar as informações clínicas.");
        }
        if (repository.existsByAtendimentoIdAndTipo(atendimentoId, RegistroAtendimento.TIPO_REGISTRO)) {
            throw erro(HttpStatus.CONFLICT,
                    "Este atendimento já possui registro. Registros não podem ser editados; adicione uma correção.");
        }
        exigirCriptografia();
        validarConteudo(req, false);

        RegistroAtendimento registro = novoRegistro(atendimento, profissionalId, req);
        registro.setTipo(RegistroAtendimento.TIPO_REGISTRO);
        RegistroAtendimento salvo = repository.save(registro);
        auditoriaService.registrar(atendimento, "PRONTUARIO_REGISTRAR");
        return RegistroAtendimentoResponse.from(salvo, nomeProfissional(profissionalId));
    }

    @Transactional
    public RegistroAtendimentoResponse corrigir(Long registroId, RegistroAtendimentoRequest req) {
        Long profissionalId = exigirProfissional();
        RegistroAtendimento original = repository.findById(registroId)
                .orElseThrow(() -> erro(HttpStatus.NOT_FOUND, "Registro não encontrado."));
        if (!Objects.equals(original.getProfissionalId(), profissionalId)) {
            throw erro(HttpStatus.FORBIDDEN, "Somente o profissional responsável pode corrigir este registro.");
        }
        if (RegistroAtendimento.TIPO_CORRECAO.equals(original.getTipo()) && original.getRegistroOriginalId() != null) {
            // Correções sempre apontam para o registro principal, mantendo a cadeia simples.
            original = repository.findById(original.getRegistroOriginalId()).orElse(original);
        }
        Atendimento atendimento = buscarAtendimentoDoProfissional(original.getAtendimentoId(), profissionalId);
        exigirCriptografia();
        validarConteudo(req, true);

        RegistroAtendimento correcao = novoRegistro(atendimento, profissionalId, req);
        correcao.setTipo(RegistroAtendimento.TIPO_CORRECAO);
        correcao.setRegistroOriginalId(original.getId());
        correcao.setMotivoCorrecao(limpar(req.motivoCorrecao()));
        RegistroAtendimento salvo = repository.save(correcao);
        auditoriaService.registrar(atendimento, "PRONTUARIO_CORRIGIR");
        return RegistroAtendimentoResponse.from(salvo, nomeProfissional(profissionalId));
    }

    public List<RegistroAtendimentoResponse> listarPorAtendimento(Long atendimentoId) {
        Long profissionalId = exigirProfissional();
        Atendimento atendimento = buscarAtendimentoDoProfissional(atendimentoId, profissionalId);
        List<RegistroAtendimento> registros = repository.findByAtendimentoIdOrderByCriadoEmAsc(atendimentoId).stream()
                .filter(r -> Objects.equals(r.getProfissionalId(), profissionalId))
                .toList();
        auditoriaService.registrar(atendimento, "PRONTUARIO_CONSULTAR");
        String nome = nomeProfissional(profissionalId);
        return registros.stream().map(r -> RegistroAtendimentoResponse.from(r, nome)).toList();
    }

    /** Histórico com prontuário de um estudante sob responsabilidade do profissional logado. */
    public List<RegistroAtendimentoResponse> listarPorAluno(Long alunoId) {
        Long profissionalId = exigirProfissional();
        if (!atendimentoRepository.existsByAlunoIdAndProfissionalId(alunoId, profissionalId)) {
            throw erro(HttpStatus.FORBIDDEN, "Este estudante não está sob sua responsabilidade.");
        }
        List<RegistroAtendimento> registros =
                repository.findByAlunoIdAndProfissionalIdOrderByCriadoEmAsc(alunoId, profissionalId);
        Set<Long> atendimentos = registros.stream().map(RegistroAtendimento::getAtendimentoId)
                .collect(Collectors.toSet());
        atendimentoRepository.findAllById(atendimentos)
                .forEach(a -> auditoriaService.registrar(a, "PRONTUARIO_CONSULTAR"));
        String nome = nomeProfissional(profissionalId);
        return registros.stream().map(r -> RegistroAtendimentoResponse.from(r, nome)).toList();
    }

    /** Lista de estudantes atendidos pelo profissional, com contadores (sem conteúdo clínico). */
    public List<ProntuarioPacienteResponse> listarPacientes() {
        Long profissionalId = exigirProfissional();
        List<Atendimento> atendimentos = atendimentoRepository.findByProfissionalId(profissionalId);
        Set<Long> comRegistro = repository
                .findByProfissionalIdAndTipo(profissionalId, RegistroAtendimento.TIPO_REGISTRO).stream()
                .map(RegistroAtendimento::getAtendimentoId)
                .collect(Collectors.toSet());

        Map<Long, List<Atendimento>> porAluno = new LinkedHashMap<>();
        for (Atendimento a : atendimentos) {
            if (a.getAlunoId() == null) continue;
            porAluno.computeIfAbsent(a.getAlunoId(), id -> new ArrayList<>()).add(a);
        }
        Map<Long, Aluno> alunos = new HashMap<>();
        alunoRepository.findAllById(porAluno.keySet()).forEach(a -> alunos.put(a.getId(), a));

        LocalDateTime agora = LocalDateTime.now(FUSO_PAP);
        List<ProntuarioPacienteResponse> resposta = new ArrayList<>();
        for (var entrada : porAluno.entrySet()) {
            List<Atendimento> lista = entrada.getValue();
            Aluno aluno = alunos.get(entrada.getKey());
            long realizados = lista.stream().filter(a -> REALIZADO.equals(a.getStatus())).count();
            long registros = lista.stream().filter(a -> comRegistro.contains(a.getId())).count();
            long pendentes = lista.stream()
                    .filter(a -> REALIZADO.equals(a.getStatus()) && !comRegistro.contains(a.getId()))
                    .count();
            LocalDateTime ultimo = lista.stream().map(Atendimento::getDataHoraInicio).filter(Objects::nonNull)
                    .filter(d -> !d.isAfter(agora)).max(Comparator.naturalOrder()).orElse(null);
            LocalDateTime proximo = lista.stream()
                    .filter(a -> "AGENDADO".equals(a.getStatus()))
                    .map(Atendimento::getDataHoraInicio).filter(Objects::nonNull)
                    .filter(d -> d.isAfter(agora)).min(Comparator.naturalOrder()).orElse(null);
            resposta.add(new ProntuarioPacienteResponse(
                    entrada.getKey(),
                    aluno == null ? "Estudante" : aluno.getNome(),
                    aluno == null ? null : aluno.getMatricula(),
                    aluno == null ? null : aluno.getCurso(),
                    lista.size(), realizados, registros, pendentes, ultimo, proximo));
        }
        resposta.sort(Comparator.comparing(ProntuarioPacienteResponse::pendentesDeRegistro).reversed()
                .thenComparing(p -> p.nome() == null ? "" : p.nome(), String.CASE_INSENSITIVE_ORDER));
        return resposta;
    }

    // ----------------------------------------------------------------- helpers

    private RegistroAtendimento novoRegistro(Atendimento atendimento, Long profissionalId,
                                             RegistroAtendimentoRequest req) {
        RegistroAtendimento r = new RegistroAtendimento();
        r.setAtendimentoId(atendimento.getId());
        r.setAlunoId(atendimento.getAlunoId());
        r.setProfissionalId(profissionalId);
        r.setDemanda(limpar(req.demanda()));
        r.setIntervencao(limpar(req.intervencao()));
        r.setEvolucao(limpar(req.evolucao()));
        r.setEncaminhamentos(limpar(req.encaminhamentos()));
        r.setCriadoEm(LocalDateTime.now(FUSO_PAP));
        return r;
    }

    private void validarConteudo(RegistroAtendimentoRequest req, boolean correcao) {
        if (req == null) throw erro(HttpStatus.BAD_REQUEST, "Informe o conteúdo do registro.");
        boolean algumCampo = naoVazio(req.demanda()) || naoVazio(req.intervencao())
                || naoVazio(req.evolucao()) || naoVazio(req.encaminhamentos());
        if (!algumCampo) {
            throw erro(HttpStatus.BAD_REQUEST, "Preencha ao menos um campo do registro clínico.");
        }
        if (correcao && !naoVazio(req.motivoCorrecao())) {
            throw erro(HttpStatus.BAD_REQUEST, "Informe o motivo da correção.");
        }
        for (String campo : new String[]{req.demanda(), req.intervencao(), req.evolucao(),
                req.encaminhamentos(), req.motivoCorrecao()}) {
            if (campo != null && campo.length() > LIMITE_CAMPO) {
                throw erro(HttpStatus.BAD_REQUEST, "Cada campo pode ter no máximo " + LIMITE_CAMPO + " caracteres.");
            }
        }
    }

    private Atendimento buscarAtendimentoDoProfissional(Long atendimentoId, Long profissionalId) {
        Atendimento atendimento = atendimentoRepository.findById(atendimentoId)
                .orElseThrow(() -> erro(HttpStatus.NOT_FOUND, "Atendimento não encontrado."));
        if (!Objects.equals(atendimento.getProfissionalId(), profissionalId)) {
            throw erro(HttpStatus.FORBIDDEN,
                    "O registro clínico é restrito ao profissional responsável pelo atendimento.");
        }
        return atendimento;
    }

    private void exigirCriptografia() {
        if (!CriptografiaClinica.configurada()) {
            throw erro(HttpStatus.SERVICE_UNAVAILABLE,
                    "O prontuário está indisponível: a coordenação técnica precisa configurar a chave PAP_CLINICAL_KEY.");
        }
    }

    private Long exigirProfissional() {
        SessionContext.SessionInfo sessao = SessionContext.get();
        if (sessao == null || sessao.userId() == null) {
            throw erro(HttpStatus.UNAUTHORIZED, "Sua sessão expirou. Entre novamente no PAP Online.");
        }
        if (!"PROFISSIONAL".equals(sessao.perfil())) {
            throw erro(HttpStatus.FORBIDDEN,
                    "O conteúdo clínico é visível exclusivamente ao profissional responsável (RGN06).");
        }
        return sessao.userId();
    }

    private String nomeProfissional(Long id) {
        return profissionalRepository.findById(id).map(p -> p.getNome()).orElse("Profissional");
    }

    private static boolean naoVazio(String valor) {
        return valor != null && !valor.isBlank();
    }

    private static String limpar(String valor) {
        return naoVazio(valor) ? valor.trim() : null;
    }

    private static ResponseStatusException erro(HttpStatus status, String mensagem) {
        return new ResponseStatusException(status, mensagem);
    }
}
