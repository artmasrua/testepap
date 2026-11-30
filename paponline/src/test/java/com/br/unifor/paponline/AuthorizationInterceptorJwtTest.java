package com.br.unifor.paponline;

import com.br.unifor.paponline.config.AuthorizationInterceptor;
import com.br.unifor.paponline.config.JwtService;
import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.entidades.Aluno;
import com.br.unifor.paponline.repository.UsuarioRepository;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** JWT no interceptor: mesmas regras de perfil da sessão, sem checagem de origem. */
class AuthorizationInterceptorJwtTest {

    private final JwtService jwt = new JwtService("segredo-de-teste-com-mais-de-32-bytes-0123456789",
            Duration.ofMinutes(15), Clock.systemUTC());
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final AuthorizationInterceptor interceptor = new AuthorizationInterceptor(jwt, usuarios);

    @BeforeEach
    void contasAtivas() {
        when(usuarios.findById(anyLong())).thenAnswer(inv -> {
            Aluno u = new Aluno();
            u.setId(inv.getArgument(0));
            u.setAtivo(true);
            u.setSuspenso(false);
            return Optional.of(u);
        });
    }

    @AfterEach
    void limpar() {
        SessionContext.clear();
    }

    private MockHttpServletResponse comToken(String metodo, String path, Long userId, String perfil) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(metodo, path);
        request.addHeader("Authorization", "Bearer " + jwt.emitir(userId, perfil).token());
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean ok = interceptor.preHandle(request, response, new Object());
        assertEquals(ok, response.getStatus() == 200, "status coerente com o retorno");
        return response;
    }

    private boolean comSessao(String metodo, String path, Long userId, String perfil) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(metodo, path);
        request.setServerPort(8080);
        request.addHeader("Origin", "http://localhost:8080");
        HttpSession session = request.getSession();
        session.setAttribute("usuarioId", userId);
        session.setAttribute("perfil", perfil);
        boolean ok = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());
        SessionContext.clear();
        return ok;
    }

    @Test
    void tokenValidoPreencheSessionContextComUsuarioEPerfil() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/relatorios/resumo");
        request.addHeader("Authorization", "Bearer " + jwt.emitir(3L, "ADMIN").token());

        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
        assertEquals(3L, SessionContext.get().userId());
        assertEquals("ADMIN", SessionContext.get().perfil());
        assertNull(request.getSession(false), "token não deve criar sessão HTTP");
    }

    @Test
    void regrasDePerfilSaoIdenticasParaSessaoEJwt() throws Exception {
        Object[][] casos = {
                {"GET", "/relatorios/relatorio.pdf", 1L, "ADMIN"},
                {"GET", "/relatorios/relatorio.pdf", 2L, "ALUNO"},
                {"GET", "/relatorios/relatorio.pdf", 3L, "PROFISSIONAL"},
                {"GET", "/alunos", 3L, "PROFISSIONAL"},
                {"GET", "/alunos/15", 3L, "PROFISSIONAL"},
                {"GET", "/alunos/15", 15L, "ALUNO"},
                {"GET", "/alunos/15", 16L, "ALUNO"},
                {"PUT", "/alunos/15", 15L, "ALUNO"},
                {"PUT", "/alunos/15", 16L, "ALUNO"},
                {"GET", "/prontuarios/pacientes", 3L, "PROFISSIONAL"},
                {"GET", "/prontuarios/pacientes", 1L, "ADMIN"},
                {"GET", "/lgpd/admin/acessos", 1L, "ADMIN"},
                {"GET", "/lgpd/admin/acessos", 2L, "ALUNO"},
                {"POST", "/avisos", 3L, "PROFISSIONAL"},
                {"POST", "/avisos", 1L, "ADMIN"},
                {"PATCH", "/atendimentos/7/falta/anular", 1L, "ADMIN"},
                {"PATCH", "/atendimentos/7/finalizar", 1L, "ADMIN"},
                {"PATCH", "/atendimentos/7/finalizar", 3L, "PROFISSIONAL"},
                {"DELETE", "/admins/9", 3L, "PROFISSIONAL"},
        };
        for (Object[] c : casos) {
            String metodo = (String) c[0], path = (String) c[1], perfil = (String) c[3];
            Long id = (Long) c[2];
            boolean sessao = comSessao(metodo, path, id, perfil);
            boolean token = comToken(metodo, path, id, perfil).getStatus() == 200;
            SessionContext.clear();
            assertEquals(sessao, token, metodo + " " + path + " como " + perfil);
        }
    }

    @Test
    void perfilSemPermissaoRecebe403() throws Exception {
        assertEquals(403, comToken("GET", "/relatorios/resumo", 2L, "ALUNO").getStatus());
        assertNull(SessionContext.get());
    }

    @Test
    void requisicaoMutavelComTokenNaoDependeDeOrigin() throws Exception {
        // Sem Origin/Referer: com sessão seria 403 (proteção CSRF); com token é aceito.
        assertEquals(200, comToken("POST", "/avisos", 1L, "ADMIN").getStatus());
    }

    @Test
    void tokenInvalidoRecebe401() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/notificacoes");
        request.addHeader("Authorization", "Bearer nao.eh.jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
    }

    @Test
    void contaSuspensaDepoisDaEmissaoPerdeAcesso() throws Exception {
        Aluno suspenso = new Aluno();
        suspenso.setId(15L);
        suspenso.setAtivo(false);
        suspenso.setSuspenso(true);
        when(usuarios.findById(15L)).thenReturn(Optional.of(suspenso));

        assertEquals(401, comToken("GET", "/alunos/15", 15L, "ALUNO").getStatus());
    }

    @Test
    void contaExcluidaPerdeAcesso() throws Exception {
        when(usuarios.findById(99L)).thenReturn(Optional.empty());
        assertEquals(401, comToken("GET", "/notificacoes", 99L, "ALUNO").getStatus());
    }

    @Test
    void semChaveConfiguradaBearerEhRecusado() throws Exception {
        AuthorizationInterceptor semJwt = new AuthorizationInterceptor(
                new JwtService("", Duration.ofMinutes(15), Clock.systemUTC()), usuarios);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/notificacoes");
        request.addHeader("Authorization", "Bearer " + jwt.emitir(1L, "ADMIN").token());
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(semJwt.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
    }

    @Test
    void sessaoDoNavegadorContinuaFuncionandoSemToken() throws Exception {
        assertTrue(comSessao("GET", "/relatorios/resumo", 1L, "ADMIN"));
        assertFalse(comSessao("GET", "/relatorios/resumo", 2L, "ALUNO"));
    }
}
