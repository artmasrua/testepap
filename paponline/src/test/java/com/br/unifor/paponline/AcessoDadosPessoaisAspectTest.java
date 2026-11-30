package com.br.unifor.paponline;

import com.br.unifor.paponline.aop.AcessoDadosPessoais;
import com.br.unifor.paponline.aop.AcessoDadosPessoaisAspect;
import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.entidades.RegistroAcessoDados;
import com.br.unifor.paponline.repository.RegistroAcessoDadosRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Exercita o aspecto por um proxy AOP real (AspectJProxyFactory), sem subir o
 * contexto Spring: prova que a anotação dispara a trilha LGPD e que o método
 * anotado não precisa conhecer a auditoria.
 */
class AcessoDadosPessoaisAspectTest {

    private final RegistroAcessoDadosRepository repository = mock(RegistroAcessoDadosRepository.class);

    /** Alvo de exemplo: o mesmo formato dos controllers anotados. */
    public static class ConsultaExemplo {
        @AcessoDadosPessoais(recurso = "ALUNO_PERFIL", finalidade = "teste",
                titularParametro = "alunoId", registrarProprioTitular = false)
        public String perfil(Long alunoId) {
            return "aluno-" + alunoId;
        }

        @AcessoDadosPessoais(recurso = "LGPD_EXPORTACAO", finalidade = "teste")
        public String exportar() {
            throw new IllegalStateException("falhou");
        }

        public String semAnotacao() {
            return "ok";
        }
    }

    private ConsultaExemplo proxy() {
        AspectJProxyFactory factory = new AspectJProxyFactory(new ConsultaExemplo());
        factory.setProxyTargetClass(true);
        factory.addAspect(new AcessoDadosPessoaisAspect(repository));
        return factory.getProxy();
    }

    @AfterEach
    void limpar() {
        SessionContext.clear();
    }

    @Test
    void registraAcessoDeTerceiroComTitularEPerfil() {
        SessionContext.set(7L, "PROFISSIONAL");

        assertEquals("aluno-15", proxy().perfil(15L));

        ArgumentCaptor<RegistroAcessoDados> captor = ArgumentCaptor.forClass(RegistroAcessoDados.class);
        verify(repository).save(captor.capture());
        RegistroAcessoDados r = captor.getValue();
        assertEquals(7L, r.getUsuarioId());
        assertEquals("PROFISSIONAL", r.getPerfil());
        assertEquals("ALUNO_PERFIL", r.getRecurso());
        assertEquals(15L, r.getTitularId());
        assertEquals("ConsultaExemplo.perfil", r.getOperacao());
        assertTrue(r.getSucesso());
        assertNull(r.getErro());
        assertNotNull(r.getOcorridoEm());
    }

    @Test
    void naoRegistraQuandoOProprioTitularConsultaSeusDados() {
        SessionContext.set(15L, "ALUNO");

        assertEquals("aluno-15", proxy().perfil(15L));

        verify(repository, never()).save(any());
    }

    @Test
    void registraFalhaEPropagaAExcecaoOriginal() {
        SessionContext.set(1L, "ADMIN");

        assertThrows(IllegalStateException.class, () -> proxy().exportar());

        ArgumentCaptor<RegistroAcessoDados> captor = ArgumentCaptor.forClass(RegistroAcessoDados.class);
        verify(repository).save(captor.capture());
        assertFalse(captor.getValue().getSucesso());
        assertEquals("IllegalStateException", captor.getValue().getErro());
        assertNull(captor.getValue().getTitularId());
    }

    @Test
    void falhaAoGravarTrilhaNaoDerrubaARequisicao() {
        SessionContext.set(1L, "ADMIN");
        when(repository.save(any())).thenThrow(new RuntimeException("banco indisponível"));

        assertEquals("aluno-15", proxy().perfil(15L));
    }

    @Test
    void metodoSemAnotacaoNaoEhAuditado() {
        SessionContext.set(1L, "ADMIN");

        assertEquals("ok", proxy().semAnotacao());

        verifyNoInteractions(repository);
    }
}
