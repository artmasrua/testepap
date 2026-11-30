package com.br.unifor.paponline.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Emissão e validação de access tokens JWT (RFC 7519) assinados com HS256
 * (HMAC-SHA256 da JCA do próprio JDK), para clientes de API.
 *
 * <p>Complementa — não substitui — a sessão HTTP usada pelo navegador.
 * Fica desabilitado enquanto {@code PAP_JWT_SECRET} não for definido; se for
 * definido com menos de 32 bytes, a aplicação não sobe (chave fraca).</p>
 *
 * <p>Validação: aceita <b>somente</b> o cabeçalho {@code alg=HS256} (rejeita
 * {@code none} e troca de algoritmo), compara a assinatura em tempo constante,
 * e confere emissor, expiração, {@code sub} numérico e perfil conhecido.
 * Não foi usada biblioteca externa porque só um algoritmo simétrico é
 * necessário; a primitiva criptográfica é a do JDK.</p>
 */
@Slf4j
@Component
public class JwtService {

    public static final String EMISSOR = "pap-online";
    public static final String CLAIM_PERFIL = "perfil";
    private static final String ALGORITMO_JWT = "HS256";
    private static final String ALGORITMO_MAC = "HmacSHA256";
    private static final int TAMANHO_MINIMO_CHAVE = 32;
    private static final int TAMANHO_MAXIMO_TOKEN = 4096;
    private static final Set<String> PERFIS = Set.of("ALUNO", "PROFISSIONAL", "ADMIN");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();
    private static final String CABECALHO = B64.encodeToString(
            "{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

    private final SecretKeySpec chave;
    private final Duration validade;
    private final Clock clock;

    @Autowired
    public JwtService(@Value("${pap.jwt.secret:}") String segredo,
                      @Value("${pap.jwt.expiracao-minutos:15}") long expiracaoMinutos) {
        this(segredo, Duration.ofMinutes(expiracaoMinutos), Clock.systemUTC());
    }

    public JwtService(String segredo, Duration validade, Clock clock) {
        if (segredo == null || segredo.isBlank()) {
            this.chave = null;
        } else {
            byte[] bytes = segredo.getBytes(StandardCharsets.UTF_8);
            if (bytes.length < TAMANHO_MINIMO_CHAVE) {
                throw new IllegalStateException(
                        "PAP_JWT_SECRET precisa ter pelo menos " + TAMANHO_MINIMO_CHAVE + " bytes (HS256).");
            }
            this.chave = new SecretKeySpec(bytes, ALGORITMO_MAC);
        }
        if (validade == null || validade.isNegative() || validade.isZero()) {
            throw new IllegalStateException("pap.jwt.expiracao-minutos deve ser positivo.");
        }
        this.validade = validade;
        this.clock = clock;
    }

    public boolean habilitado() {
        return chave != null;
    }

    public long validadeSegundos() {
        return validade.toSeconds();
    }

    public record TokenEmitido(String token, Instant expiraEm) {}

    public record Identidade(Long usuarioId, String perfil) {}

    public TokenEmitido emitir(Long usuarioId, String perfil) {
        if (!habilitado()) {
            throw new IllegalStateException("Autenticação por token desabilitada (defina PAP_JWT_SECRET).");
        }
        if (usuarioId == null || !PERFIS.contains(perfil)) {
            throw new IllegalArgumentException("Usuário ou perfil inválido para emissão de token.");
        }
        Instant agora = clock.instant();
        Instant expira = agora.plus(validade);
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", EMISSOR);
        claims.put("sub", String.valueOf(usuarioId));
        claims.put("iat", agora.getEpochSecond());
        claims.put("exp", expira.getEpochSecond());
        claims.put("jti", UUID.randomUUID().toString());
        claims.put(CLAIM_PERFIL, perfil);
        try {
            String conteudo = CABECALHO + "." + B64.encodeToString(JSON.writeValueAsBytes(claims));
            return new TokenEmitido(conteudo + "." + B64.encodeToString(assinar(conteudo)), expira);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Falha ao montar o token.", ex);
        }
    }

    /** Valida o token; vazio quando inválido, expirado ou com JWT desabilitado. */
    public Optional<Identidade> validar(String token) {
        if (!habilitado() || token == null || token.isBlank() || token.length() > TAMANHO_MAXIMO_TOKEN) {
            return Optional.empty();
        }
        String[] partes = token.split("\\.", -1);
        if (partes.length != 3 || partes[2].isEmpty()) return Optional.empty();
        try {
            JsonNode cabecalho = JSON.readTree(B64D.decode(partes[0]));
            if (cabecalho == null || !ALGORITMO_JWT.equals(cabecalho.path("alg").asText(null))) {
                return Optional.empty();
            }
            byte[] esperada = assinar(partes[0] + "." + partes[1]);
            if (!MessageDigest.isEqual(esperada, B64D.decode(partes[2]))) return Optional.empty();

            JsonNode claims = JSON.readTree(B64D.decode(partes[1]));
            if (claims == null || !claims.path("exp").canConvertToLong()) return Optional.empty();
            if (claims.path("exp").asLong() <= clock.instant().getEpochSecond()) return Optional.empty();
            if (!EMISSOR.equals(claims.path("iss").asText(null))) return Optional.empty();

            String perfil = claims.path(CLAIM_PERFIL).asText(null);
            if (!PERFIS.contains(perfil)) return Optional.empty();
            Long usuarioId = Long.valueOf(claims.path("sub").asText(""));
            return Optional.of(new Identidade(usuarioId, perfil));
        } catch (IllegalArgumentException | java.io.IOException ex) {
            // Base64 inválido, JSON quebrado ou sub não numérico (NumberFormatException).
            log.debug("Token JWT rejeitado: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private byte[] assinar(String conteudo) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO_MAC);
            mac.init(chave);
            return mac.doFinal(conteudo.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 indisponível na JVM.", ex);
        }
    }
}
