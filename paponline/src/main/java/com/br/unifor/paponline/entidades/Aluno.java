package com.br.unifor.paponline.entidades;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "aluno")
@DiscriminatorValue("ALUNO")
@Getter
@Setter
@NoArgsConstructor
public class Aluno extends Usuario {

    @Column(nullable = false, unique = true)
    private String matricula;

    @Column(nullable = false)
    private String curso;

    private String vinculo;

    @Column
    private Boolean consentimentoAceito;

    @Column(length = 40)
    private String consentimentoVersao;

    private LocalDateTime consentimentoEm;

    /** RGN02: resultado da verificação de vínculo com a Unifor (ATIVO, NAO_VERIFICADO, PENDENTE...). */
    @Column(length = 20)
    private String vinculoStatus;

    @Column(length = 30)
    private String vinculoFonte;

    private LocalDateTime vinculoVerificadoEm;
}