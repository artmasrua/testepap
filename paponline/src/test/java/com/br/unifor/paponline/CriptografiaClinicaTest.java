package com.br.unifor.paponline;

import com.br.unifor.paponline.entidades.CampoClinicoConverter;
import com.br.unifor.paponline.util.CriptografiaClinica;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CriptografiaClinicaTest {

    @AfterEach
    void restaurarChaveDeTeste() {
        CriptografiaClinica.configurar("chave-de-teste", true);
    }

    @Test
    void conteudoClinicoEhCifradoEDecifradoSemPerda() {
        CriptografiaClinica.configurar("chave-de-teste", false);
        String texto = "Queixa: ansiedade às provas — evolução positiva. ç ã é";

        String cifrado = CriptografiaClinica.cifrar(texto);

        assertTrue(cifrado.startsWith(CriptografiaClinica.PREFIXO));
        assertFalse(cifrado.contains("ansiedade"));
        assertNotEquals(cifrado, CriptografiaClinica.cifrar(texto), "IV aleatório deve gerar cifras diferentes");
        assertEquals(texto, CriptografiaClinica.decifrar(cifrado));
    }

    @Test
    void chaveDiferenteNaoExpoeConteudoEConverterNaoQuebraLeitura() {
        CriptografiaClinica.configurar("chave-original", false);
        String cifrado = new CampoClinicoConverter().convertToDatabaseColumn("conteúdo sigiloso");

        CriptografiaClinica.configurar("outra-chave", false);
        String lido = new CampoClinicoConverter().convertToEntityAttribute(cifrado);

        assertFalse(lido.contains("sigiloso"));
        assertTrue(lido.contains("protegido"));
    }

    @Test
    void semChaveConfiguradaNaoGravaTextoEmClaro() {
        CriptografiaClinica.configurar(null, false);
        assertFalse(CriptografiaClinica.configurada());
        assertThrows(IllegalStateException.class, () -> CriptografiaClinica.cifrar("texto"));
    }
}
