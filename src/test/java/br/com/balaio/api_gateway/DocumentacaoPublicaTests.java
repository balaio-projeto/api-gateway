package br.com.balaio.api_gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DocumentacaoPublicaTests {
    private static final HttpClient CLIENTE = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int porta;

    @DynamicPropertySource
    static void seguranca(DynamicPropertyRegistry registry) {
        GatewaySecurityTestFixtures.registrarSeguranca(registry);
    }

    @Test
    void paginaDeDocumentacaoAbreSemLoginComEComSemBarraFinal() throws Exception {
        for (String caminho : new String[] { "/docs", "/docs/", "/docs/index.html" }) {
            var resposta = obter(caminho);
            assertThat(resposta.statusCode()).as(caminho).isEqualTo(200);
            assertThat(resposta.body()).contains("swagger-ui").contains("/docs/swagger-inicializacao.js");
        }
    }

    @Test
    void especificacaoServidaEhAMesmaDoRepositorio() throws Exception {
        var resposta = obter("/docs/openapi.yaml");

        assertThat(resposta.statusCode()).isEqualTo(200);
        String arquivo = Files.readString(Path.of("docs", "openapi.yaml"), StandardCharsets.UTF_8);
        assertThat(resposta.body().replace("\r\n", "\n")).isEqualTo(arquivo.replace("\r\n", "\n"));
        assertThat(resposta.body()).startsWith("openapi: 3.1.0");
    }

    @Test
    void recursosDoSwaggerUiSaemDoProprioGateway() throws Exception {
        for (String caminho : new String[] { "/docs/assets/swagger-ui.css", "/docs/assets/swagger-ui-bundle.js",
                "/docs/assets/swagger-ui-standalone-preset.js", "/docs/swagger-inicializacao.js" }) {
            var resposta = obter(caminho);
            assertThat(resposta.statusCode()).as(caminho).isEqualTo(200);
            assertThat(resposta.body()).as(caminho).isNotBlank();
        }
    }

    @Test
    void documentacaoEhSomenteLeitura() throws Exception {
        var requisicao = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/docs/openapi.yaml"))
                .POST(HttpRequest.BodyPublishers.ofString("x")).build();

        var resposta = CLIENTE.send(requisicao, HttpResponse.BodyHandlers.ofString());

        assertThat(resposta.statusCode()).isGreaterThanOrEqualTo(400);
    }

    @Test
    void rotasDaApiContinuamExigindoSessao() throws Exception {
        assertThat(obter("/api/v1/usuario").statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> obter(String caminho) throws IOException, InterruptedException {
        var requisicao = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho)).GET().build();
        return CLIENTE.send(requisicao, HttpResponse.BodyHandlers.ofString());
    }
}
