package com.br.unifor.paponline.entidades;

import jakarta.persistence.Column;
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
 * Trilha LGPD de acessos a dados pessoais, gravada pelo aspecto
 * {@code AcessoDadosPessoaisAspect}. Guarda só identificadores (nunca o
 * conteúdo acessado) e é imutável, como a auditoria de atendimentos.
 */
@Entity
@Table(name = "registro_acesso_dados")
@Getter
@Setter
@NoArgsConstructor
public class RegistroAcessoDados {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long usuarioId;

    @Column(nullable = false, length = 20)
    private String perfil;

    @Column(nullable = false, length = 60)
    private String recurso;

    @Column(nullable = false, length = 160)
    private String finalidade;

    /** Titular dos dados, quando a operação é sobre um único estudante. */
    private Long titularId;

    @Column(nullable = false, length = 160)
    private String operacao;

    @Column(nullable = false)
    private Boolean sucesso;

    @Column(length = 120)
    private String erro;

    @Column(nullable = false)
    private LocalDateTime ocorridoEm;

    @PreUpdate
    @PreRemove
    private void impedirAlteracao() {
        throw new IllegalStateException("Registros de acesso a dados pessoais são imutáveis.");
    }
}
