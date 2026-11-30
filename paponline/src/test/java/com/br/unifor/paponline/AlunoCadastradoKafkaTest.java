package com.br.unifor.paponline;

import com.br.unifor.paponline.mensageria.AlunoCadastradoEvento;
import com.br.unifor.paponline.mensageria.AlunoCadastradoHandler;
import com.br.unifor.paponline.mensageria.AlunoCadastradoKafkaConsumer;
import com.br.unifor.paponline.mensageria.AlunoCadastradoKafkaProducer;
import com.br.unifor.paponline.mensageria.EventoInvalidoException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Produtor e consumidor isolados do broker (o fluxo ponta a ponta é demonstrado via docker compose). */
class AlunoCadastradoKafkaTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> template = mock(KafkaTemplate.class);
    private final AlunoCadastradoKafkaProducer producer = new AlunoCadastradoKafkaProducer(template, "pap.aluno.cadastrado");
    private final AlunoCadastradoHandler handler = mock(AlunoCadastradoHandler.class);
    private final AlunoCadastradoKafkaConsumer consumer = new AlunoCadastradoKafkaConsumer(handler);

    private AlunoCadastradoEvento evento() {
        return new AlunoCadastradoEvento("e-9", AlunoCadastradoEvento.TIPO, 1, 9L, "Medicina", "ATIVO", "2026-11-30T10:00");
    }

    @Test
    void produtorPublicaNoTopicoComChaveDoAluno() {
        when(template.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        producer.publicar(evento());

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(template).send(eq("pap.aluno.cadastrado"), eq("9"), json.capture());
        assertEquals(evento(), AlunoCadastradoEvento.deJson(json.getValue()));
    }

    @Test
    void falhaAssincronaDoBrokerNaoPropagaParaOCadastro() {
        when(template.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker fora")));

        assertDoesNotThrow(() -> producer.publicar(evento()));
    }

    @Test
    void falhaSincronaAoEnviarNaoPropagaParaOCadastro() {
        when(template.send(anyString(), anyString(), anyString()))
                .thenThrow(new RuntimeException("timeout de metadados"));

        assertDoesNotThrow(() -> producer.publicar(evento()));
    }

    @Test
    void consumidorEntregaEventoAoHandler() {
        consumer.consumir(evento().paraJson());

        verify(handler).processar(evento());
    }

    @Test
    void consumidorRejeitaMensagemInvalidaSemChamarHandler() {
        assertThrows(EventoInvalidoException.class, () -> consumer.consumir("lixo"));
        verifyNoInteractions(handler);
    }

    @Test
    void erroTransitorioDoHandlerSobeParaOErrorHandlerReprocessar() {
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("banco fora"))
                .when(handler).processar(any());

        assertThrows(org.springframework.dao.DataAccessResourceFailureException.class,
                () -> consumer.consumir(evento().paraJson()));
    }
}
