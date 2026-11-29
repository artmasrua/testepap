package com.br.unifor.paponline.util;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Criptografia em repouso (AES-256-GCM) para o conteúdo clínico dos registros de
 * atendimento (RF28 / RGN06 / Resolução CFP nº 11/2018).
 *
 * Formato gravado no banco: {@code v1:<base64(iv[12] || ciphertext || tag[16])>}.
 * A chave vem de PAP_CLINICAL_KEY (qualquer frase secreta; é derivada com SHA-256).
 * Mesmo quem tiver acesso direto ao banco (DBA, backup vazado) não lê o prontuário.
 */
public final class CriptografiaClinica {

    public static final String PREFIXO = "v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static volatile SecretKeySpec chave;
    private static volatile boolean chaveDeDesenvolvimento;

    private CriptografiaClinica() {
    }

    public static void configurar(String segredo, boolean desenvolvimento) {
        if (segredo == null || segredo.isBlank()) {
            chave = null;
            return;
        }
        chave = new SecretKeySpec(sha256(segredo.trim()), "AES");
        chaveDeDesenvolvimento = desenvolvimento;
    }

    public static boolean configurada() {
        return chave != null;
    }

    public static boolean usandoChaveDeDesenvolvimento() {
        return chaveDeDesenvolvimento;
    }

    public static String cifrar(String texto) {
        if (texto == null) return null;
        SecretKeySpec atual = chave;
        if (atual == null) {
            throw new IllegalStateException("Chave de criptografia clínica não configurada (PAP_CLINICAL_KEY).");
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, atual, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cifrado = cipher.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            byte[] saida = new byte[iv.length + cifrado.length];
            System.arraycopy(iv, 0, saida, 0, iv.length);
            System.arraycopy(cifrado, 0, saida, iv.length, cifrado.length);
            return PREFIXO + Base64.getEncoder().encodeToString(saida);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Falha ao proteger o conteúdo clínico.", ex);
        }
    }

    public static String decifrar(String valor) {
        if (valor == null) return null;
        if (!valor.startsWith(PREFIXO)) return valor;
        SecretKeySpec atual = chave;
        if (atual == null) {
            throw new IllegalStateException("Chave de criptografia clínica não configurada (PAP_CLINICAL_KEY).");
        }
        try {
            byte[] dados = Base64.getDecoder().decode(valor.substring(PREFIXO.length()));
            if (dados.length <= IV_BYTES) throw new IllegalStateException("Conteúdo clínico corrompido.");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, atual, new GCMParameterSpec(TAG_BITS, dados, 0, IV_BYTES));
            byte[] claro = cipher.doFinal(dados, IV_BYTES, dados.length - IV_BYTES);
            return new String(claro, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("Não foi possível decifrar o conteúdo clínico.", ex);
        }
    }

    private static byte[] sha256(String segredo) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(segredo.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
