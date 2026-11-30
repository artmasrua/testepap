package com.br.unifor.paponline.mensageria;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Configuração do Kafka, ativa só com {@code PAP_KAFKA_ENABLED=true}.
 * Sem ela (padrão, inclusive no Render) nenhum bean conecta ao broker.
 *
 * <p>Falhas no consumo: 3 novas tentativas com 1 s de intervalo; depois disso,
 * ou de imediato para {@link EventoInvalidoException}, a mensagem é publicada
 * em {@code <tópico>.DLT} com os cabeçalhos de exceção do Spring Kafka.</p>
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "pap.kafka.enabled", havingValue = "true")
public class KafkaMensageriaConfig {

    static final String SUFIXO_DLT = ".DLT";

    @Bean
    public NewTopic topicoAlunoCadastrado(
            @Value("${pap.kafka.topicos.aluno-cadastrado:pap.aluno.cadastrado}") String topico) {
        return TopicBuilder.name(topico).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic topicoAlunoCadastradoDlt(
            @Value("${pap.kafka.topicos.aluno-cadastrado:pap.aluno.cadastrado}") String topico) {
        return TopicBuilder.name(topico + SUFIXO_DLT).partitions(1).replicas(1).build();
    }

    @Bean
    public CommonErrorHandler papKafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate,
                                                   @Value("${pap.kafka.retry.intervalo-ms:1000}") long intervaloMs,
                                                   @Value("${pap.kafka.retry.tentativas:3}") long tentativas) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (registro, erro) -> {
                    log.error("[kafka] Mensagem de {} enviada à DLT após falha: {}",
                            registro.topic(), erro.getClass().getSimpleName());
                    // Partição negativa: o produtor escolhe a partição da DLT.
                    return new TopicPartition(registro.topic() + SUFIXO_DLT, -1);
                });
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(intervaloMs, tentativas));
        handler.addNotRetryableExceptions(EventoInvalidoException.class);
        return handler;
    }
}
