package com.br.unifor.paponline.aop;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca um endpoint que expõe ou exporta dados pessoais de estudantes.
 *
 * <p>O {@link AcessoDadosPessoaisAspect} intercepta o método e grava na trilha
 * {@code registro_acesso_dados} quem acessou, com qual perfil, qual recurso,
 * para qual finalidade e se a operação teve sucesso (LGPD art. 37 — registro
 * das operações de tratamento). O prontuário não usa esta anotação porque já
 * tem trilha própria em {@code AuditoriaAtendimentoService}.</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AcessoDadosPessoais {

    /** Recurso acessado, por exemplo {@code ALUNO_PERFIL}. */
    String recurso();

    /** Finalidade do tratamento, em texto curto. */
    String finalidade();

    /**
     * Nome do parâmetro do método que identifica o titular (ex.: {@code alunoId}).
     * Vazio quando a operação abrange vários titulares.
     */
    String titularParametro() default "";

    /**
     * Quando {@code false}, não registra o acesso feito pelo próprio titular
     * (ex.: o aluno abrindo o próprio perfil), para a trilha mostrar apenas
     * acessos de terceiros.
     */
    boolean registrarProprioTitular() default true;
}
