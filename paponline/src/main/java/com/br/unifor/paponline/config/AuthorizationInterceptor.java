package com.br.unifor.paponline.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import com.br.unifor.paponline.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Set;

@Component
public class AuthorizationInterceptor implements HandlerInterceptor {

    private static final List<String> PREFIXOS_PROTEGIDOS = List.of(
            "/alunos",
            "/profissionais",
            "/admins",
            "/atendimentos",
            "/horarios",
            "/solicitacoes",
            "/avisos",
            "/conversas",
            "/notificacoes",
            "/areas",
            "/relatorios",
            "/prontuarios",
            "/lgpd",
            "/calendario",
            "/usuarios",
            "/vinculos"
    );
    private static final Set<String> METODOS_SEM_MUTACAO = Set.of("GET", "HEAD", "OPTIONS");
    private static final String PREFIXO_BEARER = "Bearer ";

    /** Nulos quando construído sem Spring (testes): autenticação por token fica desabilitada. */
    private final JwtService jwtService;
    private final UsuarioRepository usuarioRepository;

    public AuthorizationInterceptor() {
        this(null, null);
    }

    @Autowired
    public AuthorizationInterceptor(JwtService jwtService, UsuarioRepository usuarioRepository) {
        this.jwtService = jwtService;
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) throws Exception {

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String path = request.getRequestURI();

        String bearer = extrairBearer(request);
        if (bearer != null) {
            return autenticarPorToken(request, response, path, bearer);
        }

        boolean precisaSessao = PREFIXOS_PROTEGIDOS.stream().anyMatch(path::startsWith);

        HttpSession session = request.getSession(false);
        boolean cadastroPublicoAluno = "POST".equalsIgnoreCase(request.getMethod())
                && "/alunos".equals(path);
        if (precisaSessao && !cadastroPublicoAluno
                && (session == null || session.getAttribute("usuarioId") == null)) {
            escreverErro(response, HttpStatus.UNAUTHORIZED,
                    "Sua sessão expirou. Entre novamente no PAP Online.");
            return false;
        }

        if (session != null && session.getAttribute("usuarioId") != null) {
            Long userId = ((Number) session.getAttribute("usuarioId")).longValue();
            String perfil = (String) session.getAttribute("perfil");
            SessionContext.set(userId, perfil);
            if (!METODOS_SEM_MUTACAO.contains(request.getMethod().toUpperCase())
                    && !validarOrigem(request)) {
                SessionContext.clear();
                escreverErro(response, HttpStatus.FORBIDDEN,
                        "A origem da requisição não foi validada. Atualize a página e tente novamente.");
                return false;
            }
        }

        Long sessaoUsuarioId = session == null || session.getAttribute("usuarioId") == null
                ? null : ((Number) session.getAttribute("usuarioId")).longValue();
        String sessaoPerfil = session == null ? null : (String) session.getAttribute("perfil");
        if (!autorizado(request.getMethod(), path, sessaoUsuarioId, sessaoPerfil)) {
            SessionContext.clear();
            escreverErro(response, HttpStatus.FORBIDDEN, "Você não tem permissão para esta operação.");
            return false;
        }

        return true;
    }

    /**
     * Cliente de API com {@code Authorization: Bearer <jwt>}. Aplica as mesmas regras
     * de perfil da sessão ({@link #autorizado}). Não há checagem de origem porque o
     * token não é enviado automaticamente pelo navegador (não há risco de CSRF).
     */
    private boolean autenticarPorToken(HttpServletRequest request,
                                       HttpServletResponse response,
                                       String path,
                                       String token) throws IOException {
        if (jwtService == null || !jwtService.habilitado()) {
            escreverErro(response, HttpStatus.UNAUTHORIZED,
                    "Autenticação por token não está habilitada neste ambiente.");
            return false;
        }
        JwtService.Identidade identidade = jwtService.validar(token).orElse(null);
        if (identidade == null || !contaAtiva(identidade.usuarioId())) {
            escreverErro(response, HttpStatus.UNAUTHORIZED, "Token inválido ou expirado.");
            return false;
        }
        SessionContext.set(identidade.usuarioId(), identidade.perfil());
        if (!autorizado(request.getMethod(), path, identidade.usuarioId(), identidade.perfil())) {
            SessionContext.clear();
            escreverErro(response, HttpStatus.FORBIDDEN, "Você não tem permissão para esta operação.");
            return false;
        }
        return true;
    }

    /** Conta suspensa/excluída depois da emissão perde o acesso imediatamente. */
    private boolean contaAtiva(Long usuarioId) {
        if (usuarioRepository == null) return false;
        return usuarioRepository.findById(usuarioId)
                .map(u -> !Boolean.FALSE.equals(u.getAtivo()) && !Boolean.TRUE.equals(u.getSuspenso()))
                .orElse(false);
    }

    private static String extrairBearer(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, PREFIXO_BEARER, 0, PREFIXO_BEARER.length())) {
            return null;
        }
        String token = header.substring(PREFIXO_BEARER.length()).trim();
        return token.isEmpty() ? null : token;
    }

    @Override
    public void afterCompletion(HttpServletRequest request,
                                HttpServletResponse response,
                                Object handler,
                                Exception ex) {
        SessionContext.clear();
    }

    private void escreverErro(HttpServletResponse response,
                              HttpStatus status,
                              String mensagem) throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"message\":\"" + mensagem + "\"}");
    }

    /**
     * Regras de autorização por perfil — únicas para sessão e JWT.
     * {@code usuarioId == null} significa requisição anônima (rotas públicas).
     */
    private boolean autorizado(String metodo, String path, Long usuarioId, String perfil) {
        if (usuarioId == null) {
            return true;
        }
        String method = metodo.toUpperCase();
        boolean admin = "ADMIN".equals(perfil);
        boolean profissional = "PROFISSIONAL".equals(perfil);
        boolean aluno = "ALUNO".equals(perfil);

        if (path.startsWith("/admins")) return admin;
        if (path.equals("/profissionais") && "POST".equals(method)) return admin;
        if (path.startsWith("/profissionais/")
                && !path.matches("/profissionais/\\d+/senha")
                && !Set.of("GET", "HEAD").contains(method)) {
            return admin || donoDaRota(path, usuarioId);
        }
        if (path.startsWith("/alunos/")
                && !path.matches("/alunos/\\d+/senha")
                && !Set.of("GET", "HEAD").contains(method)) {
            return admin || donoDaRota(path, usuarioId);
        }
        if (path.equals("/alunos") && "POST".equals(method)) return admin;
        if (path.equals("/alunos") && !"GET".equals(method)) {
            return admin;
        }
        if (path.equals("/alunos") && "GET".equals(method)) return admin;
        if (path.matches("/alunos/\\d+") && "GET".equals(method)) {
            return admin || profissional || donoDaRota(path, usuarioId);
        }
        if (path.startsWith("/relatorios")) return admin;
        // RGN06: conteúdo clínico exclusivo do profissional responsável.
        if (path.startsWith("/prontuarios")) return profissional;
        if (path.startsWith("/lgpd/admin")) return admin;
        if (path.startsWith("/vinculos")) return admin;
        if (path.startsWith("/calendario") && !Set.of("GET", "HEAD").contains(method)) return admin;
        if (path.startsWith("/horarios") && !Set.of("GET", "HEAD").contains(method)) {
            return admin || profissional;
        }
        if (path.startsWith("/areas") && !Set.of("GET", "HEAD").contains(method)) return admin;
        if (path.startsWith("/avisos") && !Set.of("GET", "HEAD").contains(method)) return admin;
        if (path.equals("/notificacoes") && "POST".equals(method)) return admin;
        if (path.startsWith("/atendimentos") && "ADMIN".equals(perfil)
                && !Set.of("GET", "HEAD").contains(method)) {
            // Coordenação só pode gerir faltas (justificar/anular); nunca agendar ou finalizar.
            return "PATCH".equals(method) && path.matches("/atendimentos/\\d+/falta/(justificativa|anular)");
        }
        return true;
    }

    private boolean donoDaRota(String path, Long usuarioId) {
        String[] partes = path.split("/");
        if (partes.length < 3) return false;
        try {
            return Long.parseLong(partes[2]) == usuarioId;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private boolean validarOrigem(HttpServletRequest request) {
        if ("cross-site".equalsIgnoreCase(request.getHeader("Sec-Fetch-Site"))) return false;
        String origem = request.getHeader("Origin");
        if (origem == null || origem.isBlank()) {
            String referer = request.getHeader("Referer");
            if (referer == null || referer.isBlank()) return false;
            origem = referer;
        }
        try {
            URI uri = URI.create(origem);
            int portaOrigem = uri.getPort() < 0 ? portaPadrao(uri.getScheme()) : uri.getPort();
            int portaRequisicao = request.getServerPort();
            return uri.getHost() != null
                    && uri.getHost().equalsIgnoreCase(request.getServerName())
                    && uri.getScheme() != null
                    && uri.getScheme().equalsIgnoreCase(request.getScheme())
                    && portaOrigem == portaRequisicao;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private int portaPadrao(String esquema) {
        return "https".equalsIgnoreCase(esquema) ? 443 : 80;
    }
}