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
 * Pedido do titular sobre seus dados pessoais (LGPD art. 18 / RNF04):
 * ACESSO, CORRECAO ou EXCLUSAO. A coordenação responde dentro do prazo legal.
 */
@Entity
@Table(name = "solicitacoes_lgpd")
@Getter
@Setter
@NoArgsConstructor
public class SolicitacaoLgpd {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String protocolo;

    @Column(nullable = false)
    private Long usuarioId;

    @Column(nullable = false, length = 20)
    private String perfil;

    /** ACESSO, CORRECAO, EXCLUSAO. */
    @Column(nullable = false, length = 20)
    private String tipo;

    @Column(length = 2000)
    private String descricao;

    /** ABERTA, EM_ANDAMENTO, CONCLUIDA, RECUSADA. */
    @Column(nullable = false, length = 20)
    private String status;

    @Column(length = 2000)
    private String resposta;

    private LocalDateTime criadoEm;
    private LocalDate prazoResposta;
    private LocalDateTime respondidoEm;
    private Long respondidoPorId;
}
