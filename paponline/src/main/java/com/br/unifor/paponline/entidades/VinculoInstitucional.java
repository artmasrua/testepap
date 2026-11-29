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

import java.time.LocalDateTime;

/**
 * Espelho da base de matrículas ativas fornecida pela Unifor (arquivo exportado pela
 * secretaria acadêmica). Usado para validar o vínculo no cadastro (RGN02) quando a
 * API institucional não estiver configurada.
 */
@Entity
@Table(name = "vinculos_institucionais")
@Getter
@Setter
@NoArgsConstructor
public class VinculoInstitucional {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String matricula;

    @Column(length = 160)
    private String email;

    /** GRADUACAO ou POS_GRADUACAO. */
    @Column(length = 20)
    private String tipoVinculo;

    @Column(length = 120)
    private String curso;

    @Column(nullable = false)
    private Boolean ativo = true;

    private LocalDateTime importadoEm;
}
