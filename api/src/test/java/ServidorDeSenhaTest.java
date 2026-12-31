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
class ServidorDeSenhaTest {

    @TempDir
    Path pasta;

    @Test
    void trocaEncerraOutrasSessoesELimitaErros() throws Exception {
        try (var contexto = SpringApplication.run(ApiApplication.class,
                "--server.port=0", "--evangelizare.banco=" + pasta.resolve("teste.db"))) {
            contexto.getBean(SistemaEvangelizare.class).cadastrarAdministradorInicial(
                    new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234"));
            URI url = URI.create("http://127.0.0.1:"
                    + contexto.getEnvironment().getProperty("local.server.port") + "/api/sessao");
            HttpClient cliente = HttpClient.newHttpClient();

            String atual = entrar(cliente, url);
            String outra = entrar(cliente, url);

            var troca = trocar(cliente, url, atual, "admin1234", "outraSenha123");
            assertEquals(204, troca.statusCode(), troca.body());
            atual = troca.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];

            assertEquals(200, enviar(cliente,
                    HttpRequest.newBuilder(url).header("Cookie", atual)).statusCode());
            assertEquals(401, enviar(cliente,
                    HttpRequest.newBuilder(url).header("Cookie", outra)).statusCode());

            for (int i = 0; i < 5; i++) {
                assertEquals(400, trocar(cliente, url, atual, "errada", "novaSenha123").statusCode());
            }
            assertEquals(429, trocar(cliente, url, atual, "outraSenha123", "novaSenha123").statusCode());
        }
    }

    private static String entrar(HttpClient cliente, URI url) throws Exception {
        var login = enviar(cliente, HttpRequest.newBuilder(url)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"login\":\"ADM001\",\"senha\":\"admin1234\"}")));
        assertEquals(200, login.statusCode());
        return login.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
    }

    private static HttpResponse<String> trocar(HttpClient cliente, URI url, String cookie,
            String atual, String nova) throws Exception {
        return enviar(cliente, HttpRequest.newBuilder(url.resolve("/api/usuario/senha"))
                .header("Cookie", cookie)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(
                        "{\"senhaAtual\":\"" + atual + "\",\"novaSenha\":\"" + nova + "\"}")));
    }

    private static HttpResponse<String> enviar(HttpClient cliente, HttpRequest.Builder pedido)
            throws Exception {
        return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
    }
}
