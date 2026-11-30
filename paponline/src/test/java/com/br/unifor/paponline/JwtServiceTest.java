package com.br.unifor.paponline;

import com.br.unifor.paponline.config.JwtService;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final String SEGREDO = "segredo-de-teste-com-mais-de-32-bytes-0123456789";
    private static final Instant AGORA = Instant.parse("2026-11-30T12:00:00Z");

    private JwtService servico(Instant instante) {
        return new JwtService(SEGREDO, Duration.ofMinutes(15), Clock.fixed(instante, ZoneOffset.UTC));
    }

    @Test
    void emiteEValidaTokenComUsuarioEPerfil() {
        JwtService jwt = servico(AGORA);
        JwtService.TokenEmitido emitido = jwt.emitir(42L, "PROFISSIONAL");

        JwtService.Identidade id = jwt.validar(emitido.token()).orElseThrow();
        assertEquals(42L, id.usuarioId());
        assertEquals("PROFISSIONAL", id.perfil());
        assertEquals(AGORA.plus(Duration.ofMinutes(15)), emitido.expiraEm());
        assertEquals(900, jwt.validadeSegundos());
    }

    @Test
    void tokenExpiradoEhRejeitado() {
        String token = servico(AGORA).emitir(42L, "ALUNO").token();

        assertTrue(servico(AGORA.plus(Duration.ofMinutes(14))).validar(token).isPresent());
        assertTrue(servico(AGORA.plus(Duration.ofMinutes(15))).validar(token).isEmpty());
    }

    @Test
    void assinaturaAdulteradaOuOutraChaveSaoRejeitadas() {
        String token = servico(AGORA).emitir(42L, "ALUNO").token();
        String[] partes = token.split("\\.");

        // Troca o payload para virar ADMIN mantendo a assinatura original.
        String payloadAdmin = Base64.getUrlEncoder().withoutPadding().encodeToString(
                new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8)
                        .replace("ALUNO", "ADMIN").getBytes(StandardCharsets.UTF_8));
        assertTrue(servico(AGORA).validar(partes[0] + "." + payloadAdmin + "." + partes[2]).isEmpty());

        JwtService outraChave = new JwtService("outra-chave-tambem-com-mais-de-32-bytes-xyz",
                Duration.ofMinutes(15), Clock.fixed(AGORA, ZoneOffset.UTC));
        assertTrue(outraChave.validar(token).isEmpty());
    }

    @Test
    void algoritmoNoneEhRejeitado() {
        String header = b64("{\"alg\":\"none\"}");
        String payload = b64("{\"iss\":\"pap-online\",\"sub\":\"1\",\"perfil\":\"ADMIN\",\"exp\":"
                + AGORA.plusSeconds(600).getEpochSecond() + "}");
        assertTrue(servico(AGORA).validar(header + "." + payload + ".").isEmpty());
    }

    @Test
    void lixoETokenVazioSaoRejeitados() {
        JwtService jwt = servico(AGORA);
        assertTrue(jwt.validar("abc.def.ghi").isEmpty());
        assertTrue(jwt.validar("").isEmpty());
        assertTrue(jwt.validar(null).isEmpty());
    }

    @Test
    void semSegredoFicaDesabilitadoENaoValidaNada() {
        JwtService desabilitado = new JwtService("", Duration.ofMinutes(15), Clock.systemUTC());
        assertFalse(desabilitado.habilitado());
        assertTrue(desabilitado.validar(servico(AGORA).emitir(1L, "ADMIN").token()).isEmpty());
        assertThrows(IllegalStateException.class, () -> desabilitado.emitir(1L, "ADMIN"));
    }

    @Test
    void segredoCurtoImpedeASubidaDaAplicacao() {
        assertThrows(IllegalStateException.class,
                () -> new JwtService("curto", Duration.ofMinutes(15), Clock.systemUTC()));
    }

    @Test
    void perfilDesconhecidoNaoRecebeToken() {
        assertThrows(IllegalArgumentException.class, () -> servico(AGORA).emitir(1L, "ROOT"));
        assertThrows(IllegalArgumentException.class, () -> servico(AGORA).emitir(null, "ADMIN"));
    }

    private static String b64(String json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
