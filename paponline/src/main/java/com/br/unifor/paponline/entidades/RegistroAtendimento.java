package com.br.unifor.paponline.entidades;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Registro clínico (prontuário) de um atendimento realizado — RF28/RF29.
 *
 * RGN06: o conteúdo é visível exclusivamente ao profissional responsável.
 * RGN14: depois de gravado não pode ser editado nem excluído; correções são novos
 *        registros do tipo CORRECAO ligados ao original, com data e autor.
 * Os campos de texto são cifrados em repouso (AES-256-GCM).
 */
@Entity
@Table(name = "registros_atendimento")
@Getter
@Setter
@NoArgsConstructor
public class RegistroAtendimento {

    public static final String TIPO_REGISTRO = "REGISTRO";
    public static final String TIPO_CORRECAO = "CORRECAO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long atendimentoId;

    @Column(nullable = false)
    private Long alunoId;

    /** Profissional responsável pelo atendimento e autor do registro. */
    @Column(nullable = false)
    private Long profissionalId;

    @Column(nullable = false, length = 20)
    private String tipo;

    /** Preenchido apenas em correções: id do registro original. */
    private Long registroOriginalId;

    @Convert(converter = CampoClinicoConverter.class)
    @Column(length = 20000)
    private String demanda;

    @Convert(converter = CampoClinicoConverter.class)
    @Column(length = 20000)
    private String intervencao;

    @Convert(converter = CampoClinicoConverter.class)
    @Column(length = 20000)
    private String evolucao;

    @Convert(converter = CampoClinicoConverter.class)
    @Column(length = 20000)
    private String encaminhamentos;

    @Convert(converter = CampoClinicoConverter.class)
    @Column(length = 20000)
    private String motivoCorrecao;

    @Column(nullable = false)
    private LocalDateTime criadoEm;

    @PreUpdate
    @PreRemove
    private void impedirAlteracao() {
        throw new IllegalStateException("Registros clínicos não podem ser alterados nem excluídos (RGN14).");
    }
}
