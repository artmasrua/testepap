package com.br.unifor.paponline.mensageria;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Produtor: repassa o evento de domínio ao Kafka depois que o cadastro foi
 * gravado (AFTER_COMMIT), para nunca anunciar um aluno que sofreu rollback.
 *
 * <p>Tratamento de falhas: o envio é assíncrono e o cadastro já está salvo,
 * então um broker fora do ar não quebra o cadastro — a falha fica em log
 * (ERROR) com o eventoId para reprocessamento manual. O tempo máximo de
 * bloqueio do produtor é limitado em {@code spring.kafka.producer.properties.max.block.ms}.</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "pap.kafka.enabled", havingValue = "true")
public class AlunoCadastradoKafkaProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topico;

    public AlunoCadastradoKafkaProducer(KafkaTemplate<String, String> kafkaTemplate,
                                        @Value("${pap.kafka.topicos.aluno-cadastrado:pap.aluno.cadastrado}") String topico) {
        this.kafkaTemplate = kafkaTemplate;
        this.topico = topico;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void publicar(AlunoCadastradoEvento evento) {
        String chave = String.valueOf(evento.alunoId());
        try {
            kafkaTemplate.send(topico, chave, evento.paraJson())
                    .whenComplete((resultado, erro) -> {
                        if (erro != null) {
                            log.error("[kafka] Falha ao publicar {} (eventoId={}, alunoId={}): {}",
                                    AlunoCadastradoEvento.TIPO, evento.eventoId(), evento.alunoId(),
                                    erro.getClass().getSimpleName());
                        } else {
                            log.info("[kafka] {} publicado (eventoId={}, alunoId={})",
                                    AlunoCadastradoEvento.TIPO, evento.eventoId(), evento.alunoId());
                        }
                    });
        } catch (RuntimeException erro) {
            // Ex.: metadados do tópico indisponíveis dentro de max.block.ms.
            log.error("[kafka] Envio de {} não iniciado (eventoId={}, alunoId={}): {}",
                    AlunoCadastradoEvento.TIPO, evento.eventoId(), evento.alunoId(),
                    erro.getClass().getSimpleName());
        }
    }
}
