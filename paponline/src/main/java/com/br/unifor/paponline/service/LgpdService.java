package com.br.unifor.paponline.service;

import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.dto.SolicitacaoLgpdResponse;
import com.br.unifor.paponline.entidades.Administrador;
import com.br.unifor.paponline.entidades.Aluno;
import com.br.unifor.paponline.entidades.Atendimento;
import com.br.unifor.paponline.entidades.Profissional;
import com.br.unifor.paponline.entidades.SolicitacaoLgpd;
import com.br.unifor.paponline.entidades.Usuario;
import com.br.unifor.paponline.repository.AdministradorRepository;
import com.br.unifor.paponline.repository.AreaServicoRepository;
import com.br.unifor.paponline.repository.AtendimentoRepository;
import com.br.unifor.paponline.repository.MensagemRepository;
import com.br.unifor.paponline.repository.NotificacaoRepository;
import com.br.unifor.paponline.repository.ProfissionalRepository;
import com.br.unifor.paponline.repository.SolicitacaoAdaptacaoRepository;
import com.br.unifor.paponline.repository.SolicitacaoLgpdRepository;
import com.br.unifor.paponline.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Direitos do titular (LGPD art. 18, RNF04, RF17, RGN08):
 *  - ACESSO: exportação imediata dos próprios dados em JSON + pedido formal;
 *  - CORRECAO: dados editáveis são corrigidos pelo próprio usuário; os institucionais
 *    (matrícula, curso, vínculo, CRP) por pedido à coordenação;
 *  - EXCLUSAO: anonimização da conta. Registros de atendimento e prontuário são
 *    preservados por no mínimo 5 anos (Resolução CFP nº 11/2018 / RGN08).
 */
@Service
@RequiredArgsConstructor
public class LgpdService {

    public static final int ANOS_RETENCAO = 5;
    public static final int PRAZO_RESPOSTA_DIAS = 15;
    private static final ZoneId FUSO_PAP = ZoneId.of("America/Fortaleza");
    private static final Set<String> TIPOS = Set.of("ACESSO", "CORRECAO", "EXCLUSAO");
    private static final Set<String> STATUS = Set.of("ABERTA", "EM_ANDAMENTO", "CONCLUIDA", "RECUSADA");
    private static final List<String> STATUS_ABERTOS = List.of("ABERTA", "EM_ANDAMENTO");

    private final SolicitacaoLgpdRepository repository;
    private final UsuarioRepository usuarioRepository;
    private final AtendimentoRepository atendimentoRepository;
    private final SolicitacaoAdaptacaoRepository solicitacaoAdaptacaoRepository;
    private final NotificacaoRepository notificacaoRepository;
    private final MensagemRepository mensagemRepository;
    private final ProfissionalRepository profissionalRepository;
    private final AreaServicoRepository areaRepository;
    private final AdministradorRepository administradorRepository;
    private final NotificacaoService notificacaoService;
    private final AlunoService alunoService;
    private final ProfissionalService profissionalService;

    /** Exportação dos dados pessoais do titular (direito de acesso e portabilidade). */
    public Map<String, Object> meusDados() {
        SessionContext.SessionInfo sessao = exigirSessao();
        Usuario u = usuarioRepository.findById(sessao.userId())
                .orElseThrow(() -> erro(HttpStatus.NOT_FOUND, "Usuário não encontrado."));
        LocalDateTime agora = LocalDateTime.now(FUSO_PAP);

        Map<String, Object> dados = new LinkedHashMap<>();
        dados.put("geradoEm", agora.toString());
        dados.put("controlador", "Universidade de Fortaleza (Unifor) — Programa de Apoio Psicopedagógico (PAP)");
        dados.put("baseLegal", "Lei nº 13.709/2018 (LGPD), art. 18; Resolução CFP nº 11/2018");

        Map<String, Object> cadastro = new LinkedHashMap<>();
        cadastro.put("id", u.getId());
        cadastro.put("perfil", sessao.perfil());
        cadastro.put("nome", u.getNome());
        cadastro.put("email", u.getEmail());
        cadastro.put("telefone", u.getTelefone());
        cadastro.put("fotoDePerfil", u.getFotoUrl() == null ? "não enviada" : "enviada pelo titular");
        cadastro.put("ativo", u.getAtivo());
        cadastro.put("dataCadastro", texto(u.getDataCadastro()));
        if (u instanceof Aluno a) {
            cadastro.put("matricula", a.getMatricula());
            cadastro.put("curso", a.getCurso());
            cadastro.put("vinculo", a.getVinculo());
            Map<String, Object> consentimento = new LinkedHashMap<>();
            consentimento.put("aceito", a.getConsentimentoAceito());
            consentimento.put("versaoDoTermo", a.getConsentimentoVersao());
            consentimento.put("aceitoEm", texto(a.getConsentimentoEm()));
            dados.put("consentimento", consentimento);
        } else if (u instanceof Profissional p) {
            cadastro.put("crp", p.getCrp());
            cadastro.put("cargo", p.getCargo());
            cadastro.put("areaId", p.getAreaId());
        } else if (u instanceof Administrador adm) {
            cadastro.put("cargo", adm.getCargo());
        }
        dados.put("cadastro", cadastro);

        Map<Long, String> areas = new HashMap<>();
        areaRepository.findAll().forEach(a -> areas.put(a.getId(), a.getNome()));
        Map<Long, String> nomesProfissionais = new HashMap<>();
        profissionalRepository.findAll().forEach(p -> nomesProfissionais.put(p.getId(), p.getNome()));

        if (u instanceof Aluno) {
            List<Atendimento> atendimentos = atendimentoRepository.findByAlunoId(u.getId());
            List<Map<String, Object>> agenda = new ArrayList<>();
            for (Atendimento a : atendimentos) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("inicio", texto(a.getDataHoraInicio()));
                item.put("fim", texto(a.getDataHoraFim()));
                item.put("status", a.getStatus());
                item.put("area", areas.getOrDefault(a.getAreaId(), "não informada"));
                item.put("profissional", nomesProfissionais.getOrDefault(a.getProfissionalId(), "—"));
                item.put("modalidade", a.getModalidade());
                agenda.add(item);
            }
            dados.put("atendimentos", agenda);
            dados.put("observacaoProntuario",
                    "O conteúdo clínico (prontuário) é guardado pelo profissional responsável, conforme a Resolução CFP nº 11/2018, "
                            + "e não é exportado automaticamente. Para acessá-lo, registre uma solicitação de ACESSO; "
                            + "o pedido será encaminhado ao profissional responsável.");
            dados.put("retencao", politicaRetencao(atendimentos));

            List<Map<String, Object>> adaptacoes = new ArrayList<>();
            solicitacaoAdaptacaoRepository.findByAlunoId(u.getId()).forEach(s -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("protocolo", s.getProtocolo());
                item.put("tipo", s.getTipo());
                item.put("titulo", s.getTitulo());
                item.put("justificativa", s.getJustificativa());
                item.put("status", s.getStatus());
                item.put("parecer", s.getParecer());
                item.put("enviadaEm", texto(s.getDataEnvio()));
                adaptacoes.add(item);
            });
            dados.put("solicitacoesDeAdaptacao", adaptacoes);
        } else if (u instanceof Profissional) {
            dados.put("atendimentosSobResponsabilidade", atendimentoRepository.findByProfissionalId(u.getId()).size());
        }

        List<Map<String, Object>> mensagens = new ArrayList<>();
        mensagemRepository.findByRemetenteIdOrderByEnviadaEmAsc(u.getId()).forEach(m -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("conversaId", m.getConversaId());
            item.put("enviadaEm", texto(m.getEnviadaEm()));
            item.put("conteudo", m.getConteudo());
            mensagens.add(item);
        });
        dados.put("mensagensEnviadas", mensagens);

        List<Map<String, Object>> notificacoes = new ArrayList<>();
        notificacaoRepository.findByUsuarioIdOrderByCriadaEmDesc(u.getId()).forEach(n -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("titulo", n.getTitulo());
            item.put("mensagem", n.getMensagem());
            item.put("criadaEm", texto(n.getCriadaEm()));
            item.put("lida", n.getLida());
            notificacoes.add(item);
        });
        dados.put("notificacoes", notificacoes);
        dados.put("solicitacoesLgpd", minhasSolicitacoes());
        return dados;
    }

    public Map<String, Object> politicaRetencao(List<Atendimento> atendimentos) {
        Optional<LocalDateTime> ultimo = atendimentos.stream().map(Atendimento::getDataHoraInicio)
                .filter(Objects::nonNull).max(LocalDateTime::compareTo);
        Map<String, Object> retencao = new LinkedHashMap<>();
        retencao.put("prazoMinimoAnos", ANOS_RETENCAO);
        retencao.put("fundamento", "Resolução CFP nº 11/2018 e RGN08: registros de atendimento são guardados por no mínimo 5 anos.");
        retencao.put("registrosDeAtendimentoMantidosAte",
                ultimo.map(d -> d.toLocalDate().plusYears(ANOS_RETENCAO).toString()).orElse("sem atendimentos registrados"));
        retencao.put("efeitoDaExclusao", "Nome, e-mail, telefone, foto e matrícula são anonimizados imediatamente; "
                + "a agenda e o prontuário permanecem preservados e desvinculados da identificação até o fim do prazo legal.");
        return retencao;
    }

    @Transactional
    public SolicitacaoLgpdResponse solicitar(String tipoBruto, String descricao) {
        SessionContext.SessionInfo sessao = exigirSessao();
        String tipo = tipoBruto == null ? "" : tipoBruto.trim().toUpperCase(Locale.ROOT);
        if (!TIPOS.contains(tipo)) {
            throw erro(HttpStatus.BAD_REQUEST, "Tipo de solicitação inválido. Use ACESSO, CORRECAO ou EXCLUSAO.");
        }
        String texto = descricao == null ? "" : descricao.trim();
        if ("CORRECAO".equals(tipo) && texto.isEmpty()) {
            throw erro(HttpStatus.BAD_REQUEST, "Descreva quais dados precisam ser corrigidos.");
        }
        if (texto.length() > 2000) throw erro(HttpStatus.BAD_REQUEST, "A descrição pode ter no máximo 2000 caracteres.");
        if (repository.existsByUsuarioIdAndTipoAndStatusIn(sessao.userId(), tipo, STATUS_ABERTOS)) {
            throw erro(HttpStatus.CONFLICT, "Você já possui uma solicitação deste tipo em andamento.");
        }

        LocalDateTime agora = LocalDateTime.now(FUSO_PAP);
        SolicitacaoLgpd s = new SolicitacaoLgpd();
        s.setProtocolo(gerarProtocolo(agora.getYear()));
        s.setUsuarioId(sessao.userId());
        s.setPerfil(sessao.perfil());
        s.setTipo(tipo);
        s.setDescricao(texto.isEmpty() ? null : texto);
        s.setStatus("ABERTA");
        s.setCriadoEm(agora);
        s.setPrazoResposta(agora.toLocalDate().plusDays(PRAZO_RESPOSTA_DIAS));
        SolicitacaoLgpd salva = repository.save(s);

        for (Administrador admin : administradorRepository.findAll()) {
            if (Boolean.FALSE.equals(admin.getAtivo())) continue;
            notificacaoService.criar(admin.getId(), "Nova solicitação LGPD",
                    "Pedido de " + rotuloTipo(tipo) + " (" + salva.getProtocolo() + ") aguardando resposta até "
                            + salva.getPrazoResposta() + ".", "LGPD", salva.getId());
        }
        return resposta(salva);
    }

    public List<SolicitacaoLgpdResponse> minhasSolicitacoes() {
        SessionContext.SessionInfo sessao = exigirSessao();
        return repository.findByUsuarioIdOrderByCriadoEmDesc(sessao.userId()).stream().map(this::resposta).toList();
    }

    // ------------------------------------------------------------------ coordenação

    public List<SolicitacaoLgpdResponse> listarTodas() {
        exigirAdministrador();
        return repository.findAllByOrderByCriadoEmDesc().stream().map(this::resposta).toList();
    }

    @Transactional
    public SolicitacaoLgpdResponse responder(Long id, String statusBruto, String respostaTexto) {
        SessionContext.SessionInfo sessao = exigirAdministrador();
        SolicitacaoLgpd s = repository.findById(id)
                .orElseThrow(() -> erro(HttpStatus.NOT_FOUND, "Solicitação não encontrada."));
        if (!STATUS_ABERTOS.contains(s.getStatus())) {
            throw erro(HttpStatus.CONFLICT, "Esta solicitação já foi encerrada.");
        }
        String status = statusBruto == null ? "" : statusBruto.trim().toUpperCase(Locale.ROOT);
        if (!STATUS.contains(status) || "ABERTA".equals(status)) {
            throw erro(HttpStatus.BAD_REQUEST, "Status inválido. Use EM_ANDAMENTO, CONCLUIDA ou RECUSADA.");
        }
        String texto = respostaTexto == null ? "" : respostaTexto.trim();
        if (("CONCLUIDA".equals(status) || "RECUSADA".equals(status)) && texto.isEmpty()) {
            throw erro(HttpStatus.BAD_REQUEST, "Escreva a resposta ao titular.");
        }
        if (texto.length() > 2000) throw erro(HttpStatus.BAD_REQUEST, "A resposta pode ter no máximo 2000 caracteres.");

        if ("CONCLUIDA".equals(status) && "EXCLUSAO".equals(s.getTipo())) {
            anonimizarConta(s.getUsuarioId());
        }
        s.setStatus(status);
        s.setResposta(texto.isEmpty() ? null : texto);
        s.setRespondidoEm(LocalDateTime.now(FUSO_PAP));
        s.setRespondidoPorId(sessao.userId());
        SolicitacaoLgpd salva = repository.save(s);

        if (!"EXCLUSAO".equals(s.getTipo()) || !"CONCLUIDA".equals(status)) {
            notificacaoService.criar(s.getUsuarioId(), "Atualização da sua solicitação LGPD",
                    "O pedido " + s.getProtocolo() + " (" + rotuloTipo(s.getTipo()) + ") está: " + rotuloStatus(status) + ".",
                    "LGPD", s.getId());
        }
        return resposta(salva);
    }

    private void anonimizarConta(Long usuarioId) {
        Usuario u = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> erro(HttpStatus.NOT_FOUND, "Titular não encontrado."));
        if (u instanceof Aluno) {
            alunoService.excluir(usuarioId);
        } else if (u instanceof Profissional) {
            profissionalService.excluir(usuarioId);
        } else {
            throw erro(HttpStatus.BAD_REQUEST,
                    "Contas da coordenação devem ser desativadas pelo gerenciamento de administradores.");
        }
    }

    // ------------------------------------------------------------------ helpers

    private SolicitacaoLgpdResponse resposta(SolicitacaoLgpd s) {
        Optional<Usuario> titular = usuarioRepository.findById(s.getUsuarioId());
        return SolicitacaoLgpdResponse.from(s,
                titular.map(Usuario::getNome).orElse("Titular"),
                titular.map(Usuario::getEmail).orElse(null),
                LocalDate.now(FUSO_PAP));
    }

    private String gerarProtocolo(int ano) {
        String prefixo = "LGPD-" + ano + "-";
        long seq = repository.countByProtocoloStartingWith(prefixo) + 1;
        String protocolo = String.format("%s%04d", prefixo, seq);
        while (repository.existsByProtocolo(protocolo)) {
            seq++;
            protocolo = String.format("%s%04d", prefixo, seq);
        }
        return protocolo;
    }

    private static String rotuloTipo(String tipo) {
        return switch (tipo) {
            case "ACESSO" -> "acesso aos dados";
            case "CORRECAO" -> "correção de dados";
            case "EXCLUSAO" -> "exclusão de dados";
            default -> tipo;
        };
    }

    private static String rotuloStatus(String status) {
        return switch (status) {
            case "EM_ANDAMENTO" -> "em andamento";
            case "CONCLUIDA" -> "concluída";
            case "RECUSADA" -> "recusada (veja a justificativa)";
            default -> status.toLowerCase(Locale.ROOT);
        };
    }

    private static String texto(Object valor) {
        return valor == null ? null : valor.toString();
    }

    private SessionContext.SessionInfo exigirSessao() {
        SessionContext.SessionInfo sessao = SessionContext.get();
        if (sessao == null || sessao.userId() == null) {
            throw erro(HttpStatus.UNAUTHORIZED, "Sua sessão expirou. Entre novamente no PAP Online.");
        }
        return sessao;
    }

    private SessionContext.SessionInfo exigirAdministrador() {
        SessionContext.SessionInfo sessao = exigirSessao();
        if (!"ADMIN".equals(sessao.perfil())) {
            throw erro(HttpStatus.FORBIDDEN, "Somente a coordenação pode gerenciar solicitações LGPD.");
        }
        return sessao;
    }

    private static ResponseStatusException erro(HttpStatus status, String mensagem) {
        return new ResponseStatusException(status, mensagem);
    }
}
