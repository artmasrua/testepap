package com.br.unifor.paponline.entidades;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Conteúdo binário de um anexo, guardado no banco de dados.
 *
 * O disco do Render é efêmero: arquivos gravados em PAP_UPLOAD_DIR somem a cada
 * novo deploy/reinício, e o download passava a falhar ("arquivo não disponível").
 * Guardar o conteúdo no PostgreSQL garante que o documento acompanhe o registro.
 * Fica numa tabela separada para que listar anexos não carregue os bytes.
 */
@Entity
@Table(name = "anexos_conteudo")
@Getter
@Setter
@NoArgsConstructor
public class AnexoConteudo {

    /** Mesmo id do {@link Anexo} correspondente. */
    @Id
    private Long anexoId;

    @Column(nullable = false, length = 11 * 1024 * 1024)
    private byte[] dados;
}
