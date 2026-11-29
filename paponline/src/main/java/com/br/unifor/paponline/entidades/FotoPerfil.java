package com.br.unifor.paponline.entidades;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Foto de perfil enviada pelo próprio usuário (RF14/RF15), guardada no banco. */
@Entity
@Table(name = "fotos_perfil")
@Getter
@Setter
@NoArgsConstructor
public class FotoPerfil {

    @Id
    private Long usuarioId;

    @Column(nullable = false, length = 3 * 1024 * 1024)
    private byte[] dados;

    @Column(nullable = false, length = 40)
    private String tipoMime;

    private LocalDateTime atualizadoEm;
}
