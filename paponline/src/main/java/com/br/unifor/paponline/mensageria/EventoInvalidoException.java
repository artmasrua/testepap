package com.br.unifor.paponline.mensageria;

/**
 * Mensagem que nunca vai ser processada com sucesso (JSON quebrado, campos
 * obrigatórios ausentes). O tratador de erros do Kafka não tenta de novo:
 * envia direto ao tópico de mensagens mortas (DLT).
 */
public class EventoInvalidoException extends RuntimeException {
    public EventoInvalidoException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
