package com.br.unifor.paponline.entidades;

import com.br.unifor.paponline.util.CriptografiaClinica;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Cifra/decifra automaticamente os campos clínicos ao gravar/ler do banco. */
@Converter
public class CampoClinicoConverter implements AttributeConverter<String, String> {

    static final String ILEGIVEL =
            "[Conteúdo protegido: a chave de criptografia atual é diferente da usada na gravação deste registro.]";

    @Override
    public String convertToDatabaseColumn(String valor) {
        return valor == null ? null : CriptografiaClinica.cifrar(valor);
    }

    @Override
    public String convertToEntityAttribute(String valor) {
        if (valor == null) return null;
        try {
            return CriptografiaClinica.decifrar(valor);
        } catch (IllegalStateException ex) {
            return ILEGIVEL;
        }
    }
}
