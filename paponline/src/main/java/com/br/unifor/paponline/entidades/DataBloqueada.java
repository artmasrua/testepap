package com.br.unifor.paponline.entidades;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Feriado, recesso ou ponto facultativo do calendário acadêmico (RGN16).
 * Durante o intervalo [dataInicio, dataFim] a agenda do PAP fica bloqueada.
 */
@Entity
@Table(name = "calendario_academico")
@Getter
@Setter
@NoArgsConstructor
public class DataBloqueada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate dataInicio;

    @Column(nullable = false)
    private LocalDate dataFim;

    @Column(nullable = false, length = 160)
    private String descricao;

    /** FERIADO, RECESSO, PONTO_FACULTATIVO ou OUTRO. */
    @Column(nullable = false, length = 30)
    private String tipo;

    private LocalDateTime criadoEm;

    public boolean contem(LocalDate data) {
        return data != null && !data.isBefore(dataInicio) && !data.isAfter(dataFim);
    }
}
