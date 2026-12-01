package br.com.balaio.api_gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class OpenApiCoverageTests {
    private static final Path ROUTES = Path.of("src", "main", "resources", "application.yaml");
    private static final Path MATRIX = Path.of("docs", "matriz-rotas.csv");
    private static final Path OPENAPI = Path.of("docs", "openapi.yaml");
    private static final String PREDICADO_DE_CAMINHO = "Path=";
    private static final String SUFIXO_CURINGA = "/**";

    @Test
    void cadaCaminhoRoteadoPeloGatewayEstaNoOpenApi() throws IOException {
        var documentados = caminhosDocumentados().keySet();
        var ausentes = padroesRoteados().stream()
                .filter(padrao -> documentados.stream().noneMatch(documentado -> atende(padrao, documentado)))
                .toList();
        assertThat(ausentes).as("caminhos do application.yaml sem entrada no openapi.yaml").isEmpty();
    }

    @Test
    void cadaOperacaoDaMatrizEstaNoOpenApi() throws IOException {
        var documentados = caminhosDocumentados();
        var ausentes = Files.readAllLines(MATRIX, StandardCharsets.UTF_8).stream()
                .skip(1)
                .filter(linha -> !linha.isBlank())
                .map(linha -> linha.split(",", -1))
                .filter(colunas -> documentados.entrySet().stream()
                        .noneMatch(entrada -> corresponde(colunas[1].trim(), entrada.getKey())
                                && entrada.getValue().containsKey(colunas[0].trim().toLowerCase(Locale.ROOT))))
                .map(colunas -> colunas[0].trim() + " " + colunas[1].trim())
                .distinct()
                .toList();
        assertThat(ausentes).as("operações da matriz de rotas sem entrada no openapi.yaml").isEmpty();
    }

    private static boolean atende(String padrao, String documentado) {
        if (padrao.endsWith(SUFIXO_CURINGA)) {
            String prefixo = padrao.substring(0, padrao.length() - SUFIXO_CURINGA.length());
            return documentado.equals(prefixo) || documentado.startsWith(prefixo + "/");
        }
        return corresponde(padrao, documentado);
    }

    private static boolean corresponde(String caminho, String documentado) {
        String[] partes = caminho.split("/");
        String[] modelo = documentado.split("/");
        if (partes.length != modelo.length) {
            return false;
        }
        for (int indice = 0; indice < partes.length; indice++) {
            boolean aceita = ehParametro(modelo[indice])
                    || !ehParametro(partes[indice]) && modelo[indice].equals(partes[indice]);
            if (!aceita) {
                return false;
            }
        }
        return true;
    }

    private static boolean ehParametro(String segmento) {
        return segmento.startsWith("{") && segmento.endsWith("}");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, Object>> caminhosDocumentados() throws IOException {
        return (Map<String, Map<String, Object>>) carregar(OPENAPI).get("paths");
    }

    @SuppressWarnings("unchecked")
    private static List<String> padroesRoteados() throws IOException {
        var spring = (Map<String, Object>) carregar(ROUTES).get("spring");
        var cloud = (Map<String, Object>) spring.get("cloud");
        var gateway = (Map<String, Object>) cloud.get("gateway");
        var server = (Map<String, Object>) gateway.get("server");
        var webmvc = (Map<String, Object>) server.get("webmvc");
        return ((List<Map<String, Object>>) webmvc.get("routes")).stream()
                .flatMap(rota -> ((List<String>) rota.get("predicates")).stream())
                .filter(predicado -> predicado.startsWith(PREDICADO_DE_CAMINHO))
                .flatMap(predicado -> padroes(predicado.substring(PREDICADO_DE_CAMINHO.length())))
                .toList();
    }

    private static Stream<String> padroes(String lista) {
        return Arrays.stream(lista.split(",")).map(String::trim);
    }

    private static Map<String, Object> carregar(Path arquivo) throws IOException {
        try (InputStream entrada = Files.newInputStream(arquivo)) {
            return new Yaml().load(entrada);
        }
    }
}
