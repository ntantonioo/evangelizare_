import static org.junit.jupiter.api.Assertions.assertEquals;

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
class ServidorDeLoginTest {

    @TempDir
    Path pasta;

    @Test
    void entraConsultaESai() throws Exception {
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

            assertEquals(200, enviar(cliente,
                    HttpRequest.newBuilder(url).header("Cookie", cookie)).statusCode());
            assertEquals(204, enviar(cliente,
                    HttpRequest.newBuilder(url).header("Cookie", cookie).DELETE()).statusCode());
            assertEquals(401, enviar(cliente,
                    HttpRequest.newBuilder(url).header("Cookie", cookie)).statusCode());
        }
    }

    private static HttpResponse<String> enviar(HttpClient cliente, HttpRequest.Builder pedido)
            throws Exception {
        return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
    }
}
