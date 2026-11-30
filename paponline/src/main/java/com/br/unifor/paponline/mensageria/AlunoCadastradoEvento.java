package com.br.unifor.paponline.mensageria;

import com.br.unifor.paponline.entidades.Aluno;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

/**
 * Evento de domínio {@value #TIPO}: um estudante concluiu o cadastro.
 *
 * <p>É publicado em memória pelo {@code AlunoService} (padrão Observer, via
 * {@code ApplicationEventPublisher}) e, quando o Kafka está habilitado,
 * repassado ao tópico {@code pap.aluno.cadastrado}. O payload contém só
 * identificadores e dados não sensíveis — nada de nome, e-mail ou telefone —
 * para não espalhar dados pessoais pelo broker (LGPD, minimização).</p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AlunoCadastradoEvento(
        String eventoId,
        String tipo,
        int versao,
        Long alunoId,
        String curso,
        String vinculoStatus,
        String ocorridoEm) {

    public static final String TIPO = "aluno.cadastrado";
    public static final int VERSAO = 1;

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final ZoneId FUSO_PAP = ZoneId.of("America/Fortaleza");

    public static AlunoCadastradoEvento de(Aluno aluno) {
        return new AlunoCadastradoEvento(
                UUID.randomUUID().toString(),
                TIPO,
                VERSAO,
                aluno.getId(),
                aluno.getCurso(),
                aluno.getVinculoStatus(),
                LocalDateTime.now(FUSO_PAP).toString());
    }

    public String paraJson() {
        try {
            return JSON.writeValueAsString(this);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Não foi possível serializar o evento " + TIPO, ex);
        }
    }

    /** Lê e valida a mensagem; lança {@link EventoInvalidoException} (não reprocessável). */
    public static AlunoCadastradoEvento deJson(String json) {
        AlunoCadastradoEvento evento;
        try {
            evento = JSON.readValue(json, AlunoCadastradoEvento.class);
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            throw new EventoInvalidoException("Mensagem " + TIPO + " não é um JSON válido", ex);
        }
        if (evento == null || evento.alunoId() == null || !TIPO.equals(evento.tipo())) {
            throw new EventoInvalidoException("Mensagem " + TIPO + " sem alunoId ou com tipo inesperado", null);
        }
        return evento;
    }
}
