package com.br.unifor.paponline.dto;

public record RedefinirSenhaRequest(String novaSenha) {
    @Override
    public String toString() {
        return "RedefinirSenhaRequest[novaSenha=***]";
    }
}
