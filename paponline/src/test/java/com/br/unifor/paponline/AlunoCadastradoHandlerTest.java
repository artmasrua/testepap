package com.br.unifor.paponline;

import com.br.unifor.paponline.entidades.Administrador;
import com.br.unifor.paponline.mensageria.AlunoCadastradoEvento;
import com.br.unifor.paponline.mensageria.AlunoCadastradoHandler;
import com.br.unifor.paponline.repository.AdministradorRepository;
import com.br.unifor.paponline.repository.AlunoRepository;
import com.br.unifor.paponline.repository.NotificacaoRepository;
import com.br.unifor.paponline.service.NotificacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AlunoCadastradoHandlerTest {

    private final NotificacaoService notificacoes = mock(NotificacaoService.class);
    private final NotificacaoRepository notificacaoRepository = mock(NotificacaoRepository.class);
    private final AlunoRepository alunos = mock(AlunoRepository.class);
    private final AdministradorRepository admins = mock(AdministradorRepository.class);
    private final AlunoCadastradoHandler handler =
            new AlunoCadastradoHandler(notificacoes, notificacaoRepository, alunos, admins);

    @BeforeEach
    void setUp() {
        when(alunos.existsById(10L)).thenReturn(true);
        Administrador admin = new Administrador();
        admin.setId(1L);
        when(admins.findByAtivoTrue()).thenReturn(List.of(admin));
    }

    private AlunoCadastradoEvento evento(String vinculo) {
        return new AlunoCadastradoEvento("e-1", AlunoCadastradoEvento.TIPO, 1, 10L, "Direito", vinculo, "2026-11-30T10:00");
    }

    @Test
    void enviaBoasVindasEAvisaCoordenacaoQuandoVinculoPendente() {
        handler.processar(evento("PENDENTE"));

        verify(notificacoes).criar(eq(10L), anyString(), anyString(), eq("BOAS_VINDAS"), eq(10L));
        verify(notificacoes).criar(eq(1L), anyString(), contains("Direito"), eq("VINCULO_PENDENTE"), eq(10L));
    }

    @Test
    void naoIncomodaCoordenacaoQuandoVinculoAtivo() {
        handler.processar(evento("ATIVO"));

        verify(notificacoes).criar(eq(10L), anyString(), anyString(), eq("BOAS_VINDAS"), eq(10L));
        verify(notificacoes, never()).criar(eq(1L), anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    void mensagemRepetidaNaoDuplicaNotificacoes() {
        when(notificacaoRepository.existsByUsuarioIdAndTipoAndReferenciaId(10L, "BOAS_VINDAS", 10L)).thenReturn(true);
        when(notificacaoRepository.existsByUsuarioIdAndTipoAndReferenciaId(1L, "VINCULO_PENDENTE", 10L)).thenReturn(true);

        handler.processar(evento("NAO_VERIFICADO"));

        verifyNoInteractions(notificacoes);
    }

    @Test
    void alunoRemovidoAntesDoConsumoEhIgnorado() {
        when(alunos.existsById(10L)).thenReturn(false);

        handler.processar(evento("PENDENTE"));

        verifyNoInteractions(notificacoes);
    }
}
