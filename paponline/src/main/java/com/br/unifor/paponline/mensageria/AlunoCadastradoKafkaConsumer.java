package com.br.unifor.paponline.mensageria;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumidor do tópico {@code pap.aluno.cadastrado}. Erros transitórios
 * (ex.: banco indisponível) são reprocessados pelo {@code DefaultErrorHandler}
 * configurado em {@link KafkaMensageriaConfig}; mensagens inválidas vão direto
 * ao tópico DLT.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "pap.kafka.enabled", havingValue = "true")
public class AlunoCadastradoKafkaConsumer {

    private final AlunoCadastradoHandler handler;

    @KafkaListener(
            id = "pap-aluno-cadastrado",
            topics = "${pap.kafka.topicos.aluno-cadastrado:pap.aluno.cadastrado}",
            groupId = "${pap.kafka.grupo:pap-notificacoes}")
    public void consumir(String mensagem) {
        AlunoCadastradoEvento evento = AlunoCadastradoEvento.deJson(mensagem);
        handler.processar(evento);
        log.info("[kafka] {} consumido (eventoId={}, alunoId={})",
                AlunoCadastradoEvento.TIPO, evento.eventoId(), evento.alunoId());
    }
}
