import static org.junit.jupiter.api.Assertions.assertEquals;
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
class ServidorDeTurmasTest {

    @TempDir
    Path pasta;

    @Test
    void criaTurmaETransfere() throws Exception {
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

            String catequista = id(postar(cliente, url.resolve("/api/catequistas"), cookie,
                    "{'nome':'Bia Teste','telefone':'83999999999','idade':30,'anoDeIngresso':'2020'}"));
            String turma = id(postar(cliente, url.resolve("/api/turmas"), cookie,
                    "{'nome':'Adultos','tipo':'CRISMA_ADULTO','catequistas':['" + catequista + "']}"));
            String pessoa = id(postar(cliente, url.resolve("/api/catequisandos"), cookie,
                    "{'nome':'Caio Teste','telefone':'83999999999','idade':20}"));

            var transferencia = enviar(cliente, HttpRequest
                    .newBuilder(url.resolve("/api/catequisandos/" + pessoa + "/turma"))
                    .header("Cookie", cookie)
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString("{\"turmaId\":\"" + turma + "\"}")));
            assertEquals(200, transferencia.statusCode());
            assertTrue(transferencia.body().contains("codigo"));
        }
    }

    // Cria um registro e devolve o corpo da resposta (aspas simples viram duplas).
    private static String postar(HttpClient cliente, URI destino, String cookie, String json)
            throws Exception {
        var resposta = enviar(cliente, HttpRequest.newBuilder(destino)
                .header("Cookie", cookie)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.replace('\'', '"'))));
        assertEquals(201, resposta.statusCode(), resposta.body());
        return resposta.body();
    }

    private static String id(String corpo) {
        return corpo.split("\"id\":\"", 2)[1].split("\"", 2)[0];
    }

    private static HttpResponse<String> enviar(HttpClient cliente, HttpRequest.Builder pedido)
            throws Exception {
        return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
    }
}
