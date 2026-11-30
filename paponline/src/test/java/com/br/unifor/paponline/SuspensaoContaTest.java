package com.br.unifor.paponline;

import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.entidades.Aluno;
import com.br.unifor.paponline.repository.UsuarioRepository;
import com.br.unifor.paponline.service.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Suspender (reversível) x excluir (anonimização) e redefinição de senha pela coordenação. */
class SuspensaoContaTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UsuarioService service = new UsuarioService(usuarios, encoder);

    @AfterEach
    void limpar() {
        SessionContext.clear();
    }

    private Aluno aluno() {
        Aluno a = new Aluno();
        a.setId(5L);
        a.setEmail("aluno@example.edu");
        a.setSenha(encoder.encode("Teste1234"));
        a.setAtivo(true);
        when(usuarios.findById(5L)).thenReturn(Optional.of(a));
        when(usuarios.findByEmailIgnoreCase("aluno@example.edu")).thenReturn(Optional.of(a));
        when(usuarios.save(any())).thenAnswer(inv -> inv.getArgument(0));
        return a;
    }

    @Test
    void suspensaoBloqueiaLoginEPodeSerRevertida() {
        Aluno a = aluno();
        SessionContext.set(1L, "ADMIN");
        service.suspender(5L);
        assertTrue(a.getSuspenso());
        assertFalse(a.getAtivo());

        ResponseStatusException erro = assertThrows(ResponseStatusException.class,
                () -> service.autenticar("aluno@example.edu", "Teste1234"));
        assertEquals(HttpStatus.FORBIDDEN, erro.getStatusCode());
        assertTrue(erro.getReason().contains("suspensa"));

        service.reativar(5L);
        assertFalse(a.getSuspenso());
        assertTrue(a.getAtivo());
    }

    @Test
    void contaExcluidaNaoPodeSerReativadaESoAdminSuspende() {
        Aluno a = aluno();
        SessionContext.set(5L, "ALUNO");
        assertThrows(ResponseStatusException.class, () -> service.suspender(5L));

        a.setAtivo(false);
        a.setSuspenso(false);
        SessionContext.set(1L, "ADMIN");
        assertThrows(ResponseStatusException.class, () -> service.reativar(5L));
        assertThrows(ResponseStatusException.class, () -> service.suspender(5L));
    }

    @Test
    void coordenacaoRedefineSenhaSemSenhaAtual() {
        Aluno a = aluno();
        SessionContext.set(1L, "ADMIN");
        service.redefinirSenhaPelaCoordenacao(5L, "NovaSenha9");
        assertTrue(encoder.matches("NovaSenha9", a.getSenha()));

        assertThrows(ResponseStatusException.class, () -> service.redefinirSenhaPelaCoordenacao(5L, "fraca"));
        SessionContext.set(7L, "PROFISSIONAL");
        assertThrows(ResponseStatusException.class, () -> service.redefinirSenhaPelaCoordenacao(5L, "OutraSenha9"));
    }
}
