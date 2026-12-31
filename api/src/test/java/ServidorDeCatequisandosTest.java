import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import api.ApiApplication;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import model.Administrador;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import service.SistemaEvangelizare;

// Sobe o servidor de verdade, com um banco temporário.
class ServidorDeCatequisandosTest {

    @TempDir
    Path pasta;

    @Test
    void cadastraSemExporSenha() throws Exception {
        try (var contexto = SpringApplication.run(ApiApplication.class,
                "--server.port=0", "--evangelizare.banco=" + pasta.resolve("teste.db"))) {
            contexto.getBean(SistemaEvangelizare.class).cadastrarAdministradorInicial(
                    new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234"));
            URI url = URI.create("http://127.0.0.1:"
                    + contexto.getEnvironment().getProperty("local.server.port") + "/api/sessao");
            HttpClient cliente = HttpClient.newHttpClient();

            assertEquals(401, enviar(cliente, HttpRequest.newBuilder(url)).statusCode());

            var login = enviar(cliente, HttpRequest.newBuilder(url)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            "{\"login\":\"ADM001\",\"senha\":\"admin1234\"}")));
            assertEquals(200, login.statusCode());
            String cookie = login.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];

            URI catequisandos = url.resolve("/api/catequisandos");
            assertEquals(401, enviar(cliente, HttpRequest.newBuilder(catequisandos)).statusCode());

            var cadastro = enviar(cliente, HttpRequest.newBuilder(catequisandos)
                    .header("Cookie", cookie)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            "{\"nome\":\"Ana Teste\",\"telefone\":\"83999999999\",\"idade\":10}")));
            assertEquals(201, cadastro.statusCode());

            var lista = enviar(cliente, HttpRequest.newBuilder(url.resolve("/api/catequisandos/aguardando"))
                    .header("Cookie", cookie));
            assertEquals(200, lista.statusCode());
            assertTrue(lista.body().contains("Ana Teste"));
            assertFalse(lista.body().contains("senha"));

            assertEquals(404, enviar(cliente, HttpRequest.newBuilder(url.resolve("/api/catequisandos/nao-existe"))
                    .header("Cookie", cookie)).statusCode());
        }
    }

    private static HttpResponse<String> enviar(HttpClient cliente, HttpRequest.Builder pedido)
            throws Exception {
        return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
    }
}
