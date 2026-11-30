package br.com.balaio.api_gateway.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

class GatewayClientAddressTest {
    private final GatewayClientAddress semProxiesExtras = GatewayClientAddress.onlyPrivateNetworks();

    @Test
    void clienteConectadoDiretamenteIgnoraXForwardedForForjado() {
        var request = request("203.0.113.10", "198.51.100.99");

        assertThat(semProxiesExtras.resolve(request)).isEqualTo("203.0.113.10");
    }

    @Test
    void proxyDaRedeInternaRepassaOEnderecoMaisProximoQueNaoEhConfiavel() {
        var request = request("10.0.1.5", "198.51.100.99, 203.0.113.10, 10.0.1.7");

        assertThat(semProxiesExtras.resolve(request)).isEqualTo("203.0.113.10");
    }

    @Test
    void consideraTodosOsCabecalhosXForwardedForNaOrdem() {
        var request = request("127.0.0.1", "198.51.100.99");
        request.addHeader("X-Forwarded-For", "203.0.113.10, 172.18.0.4");

        assertThat(semProxiesExtras.resolve(request)).isEqualTo("203.0.113.10");
    }

    @Test
    void semXForwardedForUsaOProprioProxy() {
        assertThat(semProxiesExtras.resolve(request("10.0.1.5", null))).isEqualTo("10.0.1.5");
    }

    @Test
    void cadeiaSomenteInternaUsaOEnderecoMaisDistante() {
        var request = request("127.0.0.1", "192.168.0.20, ::1");

        assertThat(semProxiesExtras.resolve(request)).isEqualTo("192.168.0.20");
    }

    @ParameterizedTest
    @ValueSource(strings = { "unknown", "exemplo.invalid", "999.1.1.1", "203.0.113.10:443", "" })
    void entradaInvalidaInterrompeACadeiaNoUltimoEnderecoConhecido(String invalida) {
        var request = request("10.0.1.5", "198.51.100.99, " + invalida + ", 172.18.0.4");

        assertThat(semProxiesExtras.resolve(request)).isEqualTo("172.18.0.4");
    }

    @Test
    void faixasExtrasConfiguradasTambemSaoTratadasComoProxy() {
        var comCdn = new GatewayClientAddress("198.51.100.0/24, 2001:db8::/32");

        assertThat(comCdn.resolve(request("10.0.1.5", "203.0.113.10, 198.51.100.7"))).isEqualTo("203.0.113.10");
        assertThat(comCdn.resolve(request("10.0.1.5", "203.0.113.11, 2001:db8::1"))).isEqualTo("203.0.113.11");
        assertThat(semProxiesExtras.resolve(request("10.0.1.5", "203.0.113.10, 198.51.100.7")))
                .isEqualTo("198.51.100.7");
    }

    @ParameterizedTest
    @ValueSource(strings = { "rede-interna", "10.0.0.0/33", "10.0.0.0/x", "::/129" })
    void faixaConfiguradaInvalidaImpedeAInicializacao(String faixa) {
        assertThatIllegalStateException().isThrownBy(() -> new GatewayClientAddress(faixa));
    }

    @Test
    void enderecoIpv6EhNormalizado() {
        assertThat(semProxiesExtras.resolve(request("2001:db8:0:0:0:0:0:10", null))).isEqualTo("2001:db8:0:0:0:0:0:10");
        assertThat(semProxiesExtras.resolve(request("::1", "[2001:db8::20]"))).isEqualTo("2001:db8:0:0:0:0:0:20");
    }

    @Test
    void cabecalhoDoClienteEhSubstituidoPeloEnderecoResolvido() {
        var request = request("203.0.113.10", null);
        request.addHeader(GatewayClientAddress.HEADER, "198.51.100.99");

        var encaminhada = new GatewayRequestWrapper(request, null, semProxiesExtras.resolve(request));

        assertThat(encaminhada.getHeader(GatewayClientAddress.HEADER)).isEqualTo("203.0.113.10");
        assertThat(Collections.list(encaminhada.getHeaders(GatewayClientAddress.HEADER)))
                .containsExactly("203.0.113.10");
    }

    private static MockHttpServletRequest request(String remoteAddress, String forwardedFor) {
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr(remoteAddress);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        return request;
    }
}
