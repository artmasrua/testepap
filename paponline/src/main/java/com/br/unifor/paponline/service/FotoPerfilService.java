package com.br.unifor.paponline.service;

import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.entidades.FotoPerfil;
import com.br.unifor.paponline.entidades.Usuario;
import com.br.unifor.paponline.repository.FotoPerfilRepository;
import com.br.unifor.paponline.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Upload de foto de perfil direto do dispositivo (RF14/RF15), substituindo o uso
 * exclusivo de URLs externas. Aceita JPEG, PNG e WebP de até 2 MB, validando a
 * assinatura do conteúdo (não confia só na extensão).
 */
@Service
@RequiredArgsConstructor
public class FotoPerfilService {

    public static final long MAX_BYTES = 2L * 1024 * 1024;
    private static final ZoneId FUSO_PAP = ZoneId.of("America/Fortaleza");

    private final FotoPerfilRepository repository;
    private final UsuarioRepository usuarioRepository;

    @Transactional
    public String salvar(Long usuarioId, MultipartFile arquivo) {
        exigirTitular(usuarioId);
        if (arquivo == null || arquivo.isEmpty()) {
            throw erro(HttpStatus.BAD_REQUEST, "Selecione uma imagem JPG, PNG ou WebP.");
        }
        if (arquivo.getSize() > MAX_BYTES) {
            throw erro(HttpStatus.BAD_REQUEST, "A foto deve ter no máximo 2 MB.");
        }
        byte[] dados;
        try {
            dados = arquivo.getBytes();
        } catch (IOException ex) {
            throw erro(HttpStatus.BAD_REQUEST, "Não foi possível ler a imagem enviada.");
        }
        String mime = detectarMime(dados);

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> erro(HttpStatus.NOT_FOUND, "Usuário não encontrado."));
        FotoPerfil foto = repository.findById(usuarioId).orElseGet(FotoPerfil::new);
        foto.setUsuarioId(usuarioId);
        foto.setDados(dados);
        foto.setTipoMime(mime);
        LocalDateTime agora = LocalDateTime.now(FUSO_PAP);
        foto.setAtualizadoEm(agora);
        repository.save(foto);

        String url = urlDaFoto(usuarioId, agora);
        usuario.setFotoUrl(url);
        usuarioRepository.save(usuario);
        return url;
    }

    public FotoPerfil buscar(Long usuarioId) {
        SessionContext.SessionInfo sessao = SessionContext.get();
        if (sessao == null || sessao.userId() == null) {
            throw erro(HttpStatus.UNAUTHORIZED, "Sessão expirada.");
        }
        return repository.findById(usuarioId)
                .orElseThrow(() -> erro(HttpStatus.NOT_FOUND, "Foto não encontrada."));
    }

    @Transactional
    public void remover(Long usuarioId) {
        exigirTitular(usuarioId);
        removerSemValidar(usuarioId);
    }

    /** Usado na exclusão/anonimização da conta (LGPD). */
    @Transactional
    public void removerSemValidar(Long usuarioId) {
        if (repository.existsById(usuarioId)) {
            repository.deleteById(usuarioId);
        }
        usuarioRepository.findById(usuarioId).ifPresent(u -> {
            if (u.getFotoUrl() != null) {
                u.setFotoUrl(null);
                usuarioRepository.save(u);
            }
        });
    }

    public static String urlDaFoto(Long usuarioId, LocalDateTime versao) {
        long v = versao == null ? 0 : versao.atZone(FUSO_PAP).toEpochSecond();
        return "/usuarios/" + usuarioId + "/foto?v=" + v;
    }

    /**
     * Regra para o campo fotoUrl em atualizações de perfil: ausente mantém o valor atual;
     * aceita apenas a URL interna de upload ou um endereço http(s).
     */
    public static String resolverFotoUrl(String atual, String recebida, Long usuarioId) {
        if (recebida == null) return atual;
        String valor = recebida.trim();
        if (valor.isEmpty()) return null;
        if (valor.startsWith("/usuarios/" + usuarioId + "/foto")) return valor;
        if ((valor.startsWith("https://") || valor.startsWith("http://")) && valor.length() <= 500) return valor;
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Endereço de foto inválido.");
    }

    static String detectarMime(byte[] c) {
        if (c.length >= 3 && (c[0] & 0xff) == 0xff && (c[1] & 0xff) == 0xd8 && (c[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (c.length >= 8 && (c[0] & 0xff) == 0x89 && c[1] == 'P' && c[2] == 'N' && c[3] == 'G') {
            return "image/png";
        }
        if (c.length >= 12 && c[0] == 'R' && c[1] == 'I' && c[2] == 'F' && c[3] == 'F'
                && c[8] == 'W' && c[9] == 'E' && c[10] == 'B' && c[11] == 'P') {
            return "image/webp";
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Formato não suportado. Envie JPG, PNG ou WebP.");
    }

    private void exigirTitular(Long usuarioId) {
        SessionContext.SessionInfo sessao = SessionContext.get();
        if (sessao == null || sessao.userId() == null) {
            throw erro(HttpStatus.UNAUTHORIZED, "Sessão expirada.");
        }
        if (!Objects.equals(sessao.userId(), usuarioId)) {
            throw erro(HttpStatus.FORBIDDEN, "Você só pode alterar a sua própria foto.");
        }
    }

    private static ResponseStatusException erro(HttpStatus status, String mensagem) {
        return new ResponseStatusException(status, mensagem);
    }
}
