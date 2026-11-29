package com.br.unifor.paponline.service;

import com.br.unifor.paponline.config.SessionContext;
import com.br.unifor.paponline.entidades.Aluno;
import com.br.unifor.paponline.entidades.VinculoInstitucional;
import com.br.unifor.paponline.repository.AlunoRepository;
import com.br.unifor.paponline.repository.VinculoInstitucionalRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * RGN02: verifica se o estudante possui vínculo ativo com a Unifor no cadastro.
 *
 * Fontes, por ordem (modo "auto", padrão):
 *  1. API institucional (PAP_VINCULO_API_URL + PAP_VINCULO_API_TOKEN), quando configurada;
 *  2. base de matrículas ativas importada pela coordenação (CSV da secretaria acadêmica);
 *  3. sem nenhuma fonte: apenas valida o formato e marca o cadastro como NAO_VERIFICADO.
 * Se a API estiver fora do ar, o cadastro não é bloqueado: fica PENDENTE para revisão.
 * PAP_VINCULO_MODO aceita: auto, api, base, desligado.
 */
@Slf4j
@Service
public class VinculoInstitucionalService {

    public static final String ATIVO = "ATIVO";
    public static final String INATIVO = "INATIVO";
    public static final String NAO_ENCONTRADO = "NAO_ENCONTRADO";
    public static final String PENDENTE = "PENDENTE";
    public static final String NAO_VERIFICADO = "NAO_VERIFICADO";

    private static final ZoneId FUSO_PAP = ZoneId.of("America/Fortaleza");
    private static final Pattern FORMATO_MATRICULA = Pattern.compile("^[A-Za-z0-9]{5,15}$");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final VinculoInstitucionalRepository repository;
    private final AlunoRepository alunoRepository;
    private final String modo;
    private final String apiUrl;
    private final String apiToken;
    private final HttpClient httpClient;

    public VinculoInstitucionalService(VinculoInstitucionalRepository repository,
                                       AlunoRepository alunoRepository,
                                       @Value("${pap.vinculo.modo:auto}") String modo,
                                       @Value("${pap.vinculo.api-url:}") String apiUrl,
                                       @Value("${pap.vinculo.api-token:}") String apiToken) {
        this.repository = repository;
        this.alunoRepository = alunoRepository;
        this.modo = modo == null ? "auto" : modo.trim().toLowerCase(Locale.ROOT);
        this.apiUrl = apiUrl == null ? "" : apiUrl.trim();
        this.apiToken = apiToken == null ? "" : apiToken.trim();
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    }

    public record Resultado(String status, String fonte, String tipoVinculo, String curso, String mensagem) {
        public boolean bloqueiaCadastro() {
            return INATIVO.equals(status) || NAO_ENCONTRADO.equals(status);
        }
    }

    public Resultado verificar(String matriculaBruta) {
        String matricula = matriculaBruta == null ? "" : matriculaBruta.trim();
        if ("desligado".equals(modo)) {
            return new Resultado(NAO_VERIFICADO, "DESLIGADO", null, null, "Verificação de vínculo desativada.");
        }
        if (!FORMATO_MATRICULA.matcher(matricula).matches()) {
            return new Resultado(NAO_ENCONTRADO, "FORMATO", null, null,
                    "Matrícula em formato inválido. Use apenas números e letras, como aparece no portal do aluno.");
        }
        boolean usarApi = "api".equals(modo) || ("auto".equals(modo) && !apiUrl.isEmpty());
        if (usarApi) {
            return consultarApi(matricula);
        }
        boolean usarBase = "base".equals(modo) || ("auto".equals(modo) && repository.count() > 0);
        if (usarBase) {
            return consultarBase(matricula);
        }
        return new Resultado(NAO_VERIFICADO, "FORMATO", null, null,
                "Nenhuma fonte institucional configurada; apenas o formato da matrícula foi conferido.");
    }

    /** Aplica a verificação ao aluno em cadastro. Lança 400 se a Unifor indicar vínculo inexistente/inativo. */
    public void validarNoCadastro(Aluno aluno) {
        Resultado r = verificar(aluno.getMatricula());
        if (r.bloqueiaCadastro()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Não foi possível confirmar vínculo ativo com a Unifor para esta matrícula. "
                            + "O PAP atende estudantes de graduação e pós-graduação com matrícula ativa. "
                            + (r.mensagem() == null ? "" : r.mensagem()));
        }
        aplicar(aluno, r);
    }

    private void aplicar(Aluno aluno, Resultado r) {
        aluno.setVinculoStatus(r.status());
        aluno.setVinculoFonte(r.fonte());
        aluno.setVinculoVerificadoEm(LocalDateTime.now(FUSO_PAP));
        if (r.tipoVinculo() != null && !r.tipoVinculo().isBlank()) aluno.setVinculo(r.tipoVinculo());
    }

    private Resultado consultarBase(String matricula) {
        Optional<VinculoInstitucional> registro = repository.findByMatricula(matricula);
        if (registro.isEmpty()) {
            return new Resultado(NAO_ENCONTRADO, "BASE_UNIFOR", null, null,
                    "Matrícula não consta na base de vínculos ativos. Procure a secretaria acadêmica.");
        }
        VinculoInstitucional v = registro.get();
        if (!Boolean.TRUE.equals(v.getAtivo())) {
            return new Resultado(INATIVO, "BASE_UNIFOR", v.getTipoVinculo(), v.getCurso(),
                    "A matrícula consta como inativa na base institucional.");
        }
        return new Resultado(ATIVO, "BASE_UNIFOR", v.getTipoVinculo(), v.getCurso(), "Vínculo ativo confirmado.");
    }

    /**
     * Contrato esperado da API (GET {url}?matricula=XXXX, Authorization: Bearer token):
     * {"ativo": true, "vinculo": "GRADUACAO", "curso": "Psicologia"}. 404 = não encontrado.
     */
    private Resultado consultarApi(String matricula) {
        if (apiUrl.isEmpty()) {
            return new Resultado(PENDENTE, "API_UNIFOR", null, null, "API institucional não configurada.");
        }
        try {
            String separador = apiUrl.contains("?") ? "&" : "?";
            HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(apiUrl + separador + "matricula="
                            + URLEncoder.encode(matricula, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(6))
                    .header("Accept", "application/json")
                    .GET();
            if (!apiToken.isEmpty()) req.header("Authorization", "Bearer " + apiToken);
            HttpResponse<String> resp = httpClient.send(req.build(), HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 404) {
                return new Resultado(NAO_ENCONTRADO, "API_UNIFOR", null, null, "Matrícula não encontrada na Unifor.");
            }
            if (resp.statusCode() / 100 != 2) {
                log.warn("[RGN02] API de vínculo respondeu HTTP {}", resp.statusCode());
                return new Resultado(PENDENTE, "API_UNIFOR", null, null, "Serviço institucional indisponível.");
            }
            JsonNode corpo = JSON.readTree(resp.body());
            boolean ativo = corpo.path("ativo").asBoolean(false);
            String vinculo = corpo.path("vinculo").asText(null);
            String curso = corpo.path("curso").asText(null);
            return new Resultado(ativo ? ATIVO : INATIVO, "API_UNIFOR", vinculo, curso,
                    ativo ? "Vínculo ativo confirmado." : "Matrícula inativa na Unifor.");
        } catch (IOException | IllegalArgumentException ex) {
            log.warn("[RGN02] Falha ao consultar a API de vínculo: {}", ex.getClass().getSimpleName());
            return new Resultado(PENDENTE, "API_UNIFOR", null, null, "Serviço institucional indisponível.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new Resultado(PENDENTE, "API_UNIFOR", null, null, "Consulta interrompida.");
        }
    }

    // ------------------------------------------------------------------ coordenação

    public Map<String, Object> status() {
        exigirAdministrador();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("modo", modo);
        r.put("apiConfigurada", !apiUrl.isEmpty());
        r.put("registrosNaBase", repository.count());
        r.put("fonteAtual", descreverFonte());
        Map<String, Long> porStatus = new LinkedHashMap<>();
        for (Aluno a : alunoRepository.findByAtivoTrue()) {
            porStatus.merge(a.getVinculoStatus() == null ? "SEM_VERIFICACAO" : a.getVinculoStatus(), 1L, Long::sum);
        }
        r.put("alunosPorStatus", porStatus);
        return r;
    }

    private String descreverFonte() {
        if ("desligado".equals(modo)) return "Verificação desligada";
        if ("api".equals(modo) || ("auto".equals(modo) && !apiUrl.isEmpty())) return "API institucional da Unifor";
        if ("base".equals(modo) || ("auto".equals(modo) && repository.count() > 0)) return "Base de matrículas importada";
        return "Somente formato da matrícula (nenhuma fonte configurada)";
    }

    /**
     * Importa CSV da secretaria: matricula;tipo_vinculo;curso;email;situacao (cabeçalho opcional,
     * separador ";" ou ","). situacao = ATIVO/INATIVO (padrão ATIVO). Substitui a base anterior.
     */
    @Transactional
    public Map<String, Object> importar(MultipartFile arquivo) {
        exigirAdministrador();
        if (arquivo == null || arquivo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie o arquivo CSV da base de matrículas.");
        }
        if (arquivo.getSize() > 5L * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O arquivo deve ter no máximo 5 MB.");
        }
        String conteudo;
        try {
            conteudo = new String(arquivo.getBytes(), StandardCharsets.UTF_8).replace("﻿", "");
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não foi possível ler o arquivo.");
        }
        Map<String, VinculoInstitucional> novos = new LinkedHashMap<>();
        int ignoradas = 0;
        LocalDateTime agora = LocalDateTime.now(FUSO_PAP);
        for (String linha : conteudo.split("\\r?\\n")) {
            if (linha.isBlank()) continue;
            String[] c = linha.split(linha.contains(";") ? ";" : ",", -1);
            String matricula = c[0].trim().replace("\"", "");
            if (matricula.equalsIgnoreCase("matricula")) continue;
            if (!FORMATO_MATRICULA.matcher(matricula).matches()) {
                ignoradas++;
                continue;
            }
            VinculoInstitucional v = new VinculoInstitucional();
            v.setMatricula(matricula);
            v.setTipoVinculo(campo(c, 1, 20) == null ? null : campo(c, 1, 20).toUpperCase(Locale.ROOT));
            v.setCurso(campo(c, 2, 120));
            v.setEmail(campo(c, 3, 160));
            String situacao = campo(c, 4, 20);
            v.setAtivo(situacao == null || !situacao.toUpperCase(Locale.ROOT).startsWith("INAT"));
            v.setImportadoEm(agora);
            novos.put(matricula, v);
        }
        if (novos.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Nenhuma matrícula válida encontrada. Formato esperado: matricula;tipo_vinculo;curso;email;situacao");
        }
        // deleteAllInBatch executa o DELETE imediatamente; com deleteAll o Hibernate faria os
        // INSERTs antes e violaria a unicidade da matrícula ao reimportar a mesma base.
        repository.deleteAllInBatch();
        repository.saveAll(novos.values());
        long ativos = novos.values().stream().filter(v -> Boolean.TRUE.equals(v.getAtivo())).count();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("importados", novos.size());
        r.put("ativos", ativos);
        r.put("linhasIgnoradas", ignoradas);
        return r;
    }

    /** Reverifica todos os estudantes ativos (ex.: após nova importação ou início de semestre). */
    @Transactional
    public Map<String, Long> reverificarTodos() {
        exigirAdministrador();
        Map<String, Long> resumo = new LinkedHashMap<>();
        for (Aluno aluno : alunoRepository.findByAtivoTrue()) {
            Resultado r = verificar(aluno.getMatricula());
            aplicar(aluno, r);
            alunoRepository.save(aluno);
            resumo.merge(r.status(), 1L, Long::sum);
        }
        return resumo;
    }

    public Resultado testar(String matricula) {
        exigirAdministrador();
        return verificar(matricula);
    }

    private static String campo(String[] c, int i, int max) {
        if (i >= c.length) return null;
        String v = c[i].trim().replace("\"", "");
        if (v.isEmpty()) return null;
        return v.length() > max ? v.substring(0, max) : v;
    }

    private void exigirAdministrador() {
        SessionContext.SessionInfo sessao = SessionContext.get();
        if (sessao == null || !"ADMIN".equals(sessao.perfil())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Somente a coordenação pode gerenciar vínculos.");
        }
    }
}
