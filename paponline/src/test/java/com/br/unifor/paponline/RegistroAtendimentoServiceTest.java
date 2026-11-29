package com.br.unifor.paponline;

import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.dto.RegistroAtendimentoRequest;
import com.br.unifor.paponline.entidades.Atendimento;
import com.br.unifor.paponline.entidades.RegistroAtendimento;
import com.br.unifor.paponline.repository.AlunoRepository;
import com.br.unifor.paponline.repository.AtendimentoRepository;
import com.br.unifor.paponline.repository.ProfissionalRepository;
import com.br.unifor.paponline.repository.RegistroAtendimentoRepository;
import com.br.unifor.paponline.service.AuditoriaAtendimentoService;
import com.br.unifor.paponline.service.RegistroAtendimentoService;
import com.br.unifor.paponline.util.CriptografiaClinica;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** RF28/RF29 com RGN06 (confidencialidade) e RGN14 (imutabilidade). */
class RegistroAtendimentoServiceTest {

    private final RegistroAtendimentoRepository registros = mock(RegistroAtendimentoRepository.class);
    private final AtendimentoRepository atendimentos = mock(AtendimentoRepository.class);
    private final RegistroAtendimentoService service = new RegistroAtendimentoService(
            registros, atendimentos, mock(AlunoRepository.class), mock(ProfissionalRepository.class),
            mock(AuditoriaAtendimentoService.class));

    private final RegistroAtendimentoRequest conteudo =
            new RegistroAtendimentoRequest("Demanda", "Intervenção", "Evolução", "Retorno", null);

    @BeforeEach
    void configurarChave() {
        CriptografiaClinica.configurar("chave-de-teste", true);
    }

    @AfterEach
    void limpar() {
        SessionContext.clear();
    }

    private Atendimento atendimento(String status) {
        Atendimento a = new Atendimento();
        a.setId(5L);
        a.setAlunoId(10L);
        a.setProfissionalId(20L);
        a.setStatus(status);
        when(atendimentos.findById(5L)).thenReturn(Optional.of(a));
        return a;
    }

    @Test
    void coordenacaoEEstudanteNaoAcessamConteudoClinico() {
        atendimento("REALIZADO");
        for (String perfil : new String[]{"ADMIN", "ALUNO"}) {
            SessionContext.set(10L, perfil);
            ResponseStatusException erro = assertThrows(ResponseStatusException.class,
                    () -> service.listarPorAtendimento(5L));
            assertEquals(HttpStatus.FORBIDDEN, erro.getStatusCode());
        }
    }

    @Test
    void outroProfissionalNaoRegistraNemConsulta() {
        atendimento("REALIZADO");
        SessionContext.set(99L, "PROFISSIONAL");
        assertThrows(ResponseStatusException.class, () -> service.registrar(5L, conteudo));
        assertThrows(ResponseStatusException.class, () -> service.listarPorAtendimento(5L));
        verify(registros, never()).save(any());
    }

    @Test
    void registroExigeAtendimentoRealizadoEEhUnico() {
        atendimento("AGENDADO");
        SessionContext.set(20L, "PROFISSIONAL");
        assertThrows(ResponseStatusException.class, () -> service.registrar(5L, conteudo));

        atendimento("REALIZADO");
        when(registros.existsByAtendimentoIdAndTipo(5L, RegistroAtendimento.TIPO_REGISTRO)).thenReturn(true);
        ResponseStatusException erro = assertThrows(ResponseStatusException.class, () -> service.registrar(5L, conteudo));
        assertEquals(HttpStatus.CONFLICT, erro.getStatusCode());
        verify(registros, never()).save(any());
    }

    @Test
    void responsavelRegistraAtendimentoRealizado() {
        atendimento("REALIZADO");
        SessionContext.set(20L, "PROFISSIONAL");
        when(registros.save(any(RegistroAtendimento.class))).thenAnswer(inv -> inv.getArgument(0));

        var salvo = service.registrar(5L, conteudo);

        assertEquals(10L, salvo.alunoId());
        assertEquals(20L, salvo.profissionalId());
        assertEquals(RegistroAtendimento.TIPO_REGISTRO, salvo.tipo());
    }

    @Test
    void correcaoExigeMotivoEApontaParaOriginal() {
        atendimento("REALIZADO");
        SessionContext.set(20L, "PROFISSIONAL");
        RegistroAtendimento original = new RegistroAtendimento();
        original.setId(1L);
        original.setAtendimentoId(5L);
        original.setProfissionalId(20L);
        original.setTipo(RegistroAtendimento.TIPO_REGISTRO);
        when(registros.findById(1L)).thenReturn(Optional.of(original));
        when(registros.save(any(RegistroAtendimento.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThrows(ResponseStatusException.class, () -> service.corrigir(1L, conteudo));

        var correcao = service.corrigir(1L, new RegistroAtendimentoRequest(null, null, "Complemento", null, "Omissão"));
        assertEquals(RegistroAtendimento.TIPO_CORRECAO, correcao.tipo());
        assertEquals(1L, correcao.registroOriginalId());
    }
}
