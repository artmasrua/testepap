package com.br.unifor.paponline.entidades;

import com.br.unifor.paponline.util.PrazoSolicitacao;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "solicitacoes_adaptacao")
@Getter
@Setter
@NoArgsConstructor
public class SolicitacaoAdaptacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String protocolo;

    @Column(nullable = false)
    private Long alunoId;

    private Long areaId;

    private Long profissionalId;

    @Column(nullable = false)
    private String tipo; // PROVA, PRAZO, MATERIAL, DISPENSA, LOCAL_PROVA, OUTRO

    @Column(nullable = false)
    private String titulo;

    @Column(nullable = false, length = 2000)
    private String justificativa;

    @Column(nullable = false)
    private String status; // ENVIADA, EM_ANALISE, DEFERIDA, INDEFERIDA, PENDENTE_DOCUMENTACAO

    @Column(length = 2000)
    private String parecer;

    private LocalDate prazoParecer;
    private LocalDateTime dataEnvio;
    private LocalDateTime dataParecer;

    /** Quando a sinalização automática de atraso (RGN13) foi enviada; evita avisos repetidos. */
    @JsonIgnore
    private LocalDateTime atrasoNotificadoEm;

    /** RGN13: análise pendente além de 5 dias úteis (calculado, não persistido). */
    @JsonProperty(value = "atrasada", access = JsonProperty.Access.READ_ONLY)
    public boolean isAtrasada() {
        return PrazoSolicitacao.estaAtrasada(this, LocalDate.now(ZoneId.of("America/Fortaleza")));
    }

    /** Dias corridos desde o fim do prazo (0 quando dentro do prazo). */
    @JsonProperty(value = "diasEmAtraso", access = JsonProperty.Access.READ_ONLY)
    public long getDiasEmAtraso() {
        if (!isAtrasada()) return 0;
        return ChronoUnit.DAYS.between(prazoParecer, LocalDate.now(ZoneId.of("America/Fortaleza")));
    }
}