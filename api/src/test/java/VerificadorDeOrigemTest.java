import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import api.seguranca.VerificadorDeOrigem;

// só entra pedido que ALTERA dados se vier do próprio site
class VerificadorDeOrigemTest {

    private static final String SITE = "catequese.exemplo.org";

    private final VerificadorDeOrigem verificador = new VerificadorDeOrigem(List.of());

    private boolean post(String origin, String referer, String secFetchSite) {
        return verificador.permitido("POST", origin, referer, secFetchSite, SITE);
    }

    @Test
    @DisplayName("consultas passam sempre, de qualquer origem")
    void consultasPassam() {
        for (String metodo : List.of("GET", "HEAD", "OPTIONS", "TRACE", "get")) {
            assertTrue(verificador.permitido(metodo, "https://mal.exemplo", null, "cross-site", SITE), metodo);
        }
    }

    @Test
    @DisplayName("pedido que altera dados, com Origin do próprio site, passa")
    void origemDoSite() {
        assertTrue(post("https://catequese.exemplo.org", null, null));
        assertTrue(post("https://CATEQUESE.exemplo.org", null, null), "maiúsculas não importam");
        assertTrue(verificador.permitido("DELETE", "https://catequese.exemplo.org", null, null, SITE));
    }

    @Test
    @DisplayName("Origin de outro site é recusado")
    void origemDeOutroSite() {
        assertFalse(post("https://mal.exemplo", null, null));
        assertFalse(post("http://mal.exemplo", null, null));
        assertFalse(post("https://catequese.exemplo.org.mal.exemplo", null, null), "não basta começar igual");
        assertFalse(post("https://mal-catequese.exemplo.org", null, null));
    }

    @Test
    @DisplayName("a porta faz parte do servidor")
    void porta() {
        assertTrue(verificador.permitido("POST", "http://localhost:8080", null, null, "localhost:8080"));
        assertFalse(verificador.permitido("POST", "http://localhost:9999", null, null, "localhost:8080"));
        assertFalse(verificador.permitido("POST", "http://localhost", null, null, "localhost:8080"));
    }

    @Test
    @DisplayName("Origin 'null', vazio, com caminho, com usuário ou fora do formato é recusado")
    void origemMalFormada() {
        for (String origem : List.of("null", "", "   ", "catequese.exemplo.org", "https://catequese.exemplo.org/",
                "https://catequese.exemplo.org/x", "https://usuario@catequese.exemplo.org",
                "https://catequese.exemplo.org?x=1", "javascript://catequese.exemplo.org")) {
            assertFalse(post(origem, null, null), "[" + origem + "]");
        }
    }

    @Test
    @DisplayName("com Origin, ele decide: o Sec-Fetch-Site e o Referer não corrigem uma origem errada")
    void originDecide() {
        assertFalse(post("https://mal.exemplo", "https://catequese.exemplo.org/pagina", "same-origin"));
    }

    @Test
    @DisplayName("sem Origin, vale o Sec-Fetch-Site: só o mesmo site (ou o usuário digitando)")
    void secFetchSite() {
        assertTrue(post(null, null, "same-origin"));
        assertTrue(post(null, null, "none"));
        assertTrue(post(null, null, " Same-Origin "));
        assertFalse(post(null, null, "cross-site"));
        assertFalse(post(null, null, "same-site"), "outro subdomínio não é o mesmo site");
        assertFalse(post(null, "https://catequese.exemplo.org/p", "cross-site"));
    }

    @Test
    @DisplayName("sem Origin nem Sec-Fetch-Site, vale o Referer")
    void referer() {
        assertTrue(post(null, "https://catequese.exemplo.org/pagina?x=1", null));
        assertFalse(post(null, "https://mal.exemplo/pagina", null));
        assertFalse(post(null, "https://mal.exemplo/https://catequese.exemplo.org/", null));
        assertFalse(post(null, "lixo", null));
    }

    @Test
    @DisplayName("sem nenhum dos três: não é navegador (curl, outro programa), e passa")
    void naoENavegador() {
        assertTrue(post(null, null, null));
    }

    @Test
    @DisplayName("sem o servidor do pedido, com Origin, não há como conferir: recusa")
    void semServidor() {
        assertFalse(verificador.permitido("POST", "https://catequese.exemplo.org", null, null, null));
    }

    @Test
    @DisplayName("método ausente é recusado")
    void semMetodo() {
        assertFalse(verificador.permitido(null, null, null, null, SITE));
    }

    @Test
    @DisplayName("origens extras configuradas também passam (por exemplo, o site em outro endereço)")
    void origensExtras() {
        VerificadorDeOrigem comExtras = new VerificadorDeOrigem(
                List.of("https://site.paroquia.org", "  HTTPS://OUTRO.paroquia.org ", "", "   "));

        assertTrue(comExtras.permitido("POST", "https://site.paroquia.org", null, null, SITE));
        assertTrue(comExtras.permitido("POST", "https://outro.paroquia.org", null, null, SITE));
        assertFalse(comExtras.permitido("POST", "https://mal.exemplo", null, null, SITE));
        assertTrue(comExtras.permitido("POST", "https://catequese.exemplo.org", null, null, SITE),
                "o próprio site continua valendo");
    }

    @Test
    @DisplayName("a lista de origens extras pode ser nula")
    void listaNula() {
        assertDoesNotThrow(() -> new VerificadorDeOrigem(null));
    }
}
