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
class ServidorDePerfilTest {

    @TempDir
    Path pasta;

    @Test
    void consultaOPerfilEEnviaAPropriaFoto() throws Exception {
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

            URI perfil = url.resolve("/api/perfil");
            assertEquals(200, enviar(cliente,
                    HttpRequest.newBuilder(perfil).header("Cookie", cookie)).statusCode());
            URI foto = url.resolve("/api/perfil/foto");
            assertEquals(401, enviar(cliente, HttpRequest.newBuilder(foto)).statusCode());

            // "/9j/4A==" são os primeiros bytes de um JPEG; "dGV4dG8=" é texto comum
            for (var caso : new String[][] {{"dGV4dG8=", "400"}, {"/9j/4A==", "204"}}) {
                assertEquals(Integer.parseInt(caso[1]), enviar(cliente, HttpRequest.newBuilder(foto)
                        .header("Cookie", cookie)
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString("{\"foto\":\"" + caso[0] + "\"}")))
                        .statusCode());
            }
            assertEquals(200, enviar(cliente,
                    HttpRequest.newBuilder(foto).header("Cookie", cookie)).statusCode());
        }
    }

    private static HttpResponse<String> enviar(HttpClient cliente, HttpRequest.Builder pedido)
            throws Exception {
        return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
    }
}
