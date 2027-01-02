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
class ServidorDeFrequenciaTest {

    @TempDir
    Path pasta;

    @Test
    void catequistaMarcaFalta() throws Exception {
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

            postar(cliente, url.resolve("/api/noticias"), cookie,
                    "{'titulo':'Aviso geral','conteudo':'Texto','tipo':'AVISO'}");

            String cadastro = postar(cliente, url.resolve("/api/catequistas"), cookie,
                    "{'nome':'Bia Teste','telefone':'83999999999','idade':30,'anoDeIngresso':'2020'}");
            String turma = id(postar(cliente, url.resolve("/api/turmas"), cookie,
                    "{'nome':'Adultos','tipo':'CRISMA_ADULTO','catequistas':['" + id(cadastro) + "']}"));

            String codigo = campo(cadastro, "codigo");
            var entrada = enviar(cliente, HttpRequest.newBuilder(url)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"login\":\""
                            + campo(cadastro, "login") + "\",\"senha\":\"" + codigo + "\"}")));
            assertEquals(200, entrada.statusCode(), entrada.body());
            String sessao = entrada.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];

            var troca = enviar(cliente, HttpRequest.newBuilder(url.resolve("/api/usuario/senha"))
                    .header("Cookie", sessao)
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString("{\"senhaAtual\":\"" + codigo
                            + "\",\"novaSenha\":\"senhaNova123\"}")));
            assertEquals(204, troca.statusCode(), troca.body());
            sessao = troca.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];

            String aluno = id(postar(cliente, url.resolve("/api/catequisandos"), cookie,
                    "{'nome':'Caio Teste','telefone':'83999999999','idade':20,'turmaId':'" + turma + "'}"));
            URI chamada = url.resolve("/api/frequencia/turmas/" + turma);
            String falta = "{\"data\":\"2026-01-10\",\"marcas\":[{\"id\":\"" + aluno
                    + "\",\"situacao\":\"FALTA\"}]}";
            assertEquals(204, enviar(cliente, HttpRequest.newBuilder(chamada)
                    .header("Cookie", sessao)
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(falta))).statusCode());
            // a administração consulta, mas não marca
            assertEquals(403, enviar(cliente, HttpRequest.newBuilder(chamada)
                    .header("Cookie", cookie)
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(falta))).statusCode());
            var lista = enviar(cliente, HttpRequest
                    .newBuilder(url.resolve("/api/frequencia/turmas/" + turma + "?data=2026-01-10"))
                    .header("Cookie", cookie));
            assertEquals(200, lista.statusCode(), lista.body());
            assertTrue(lista.body().contains("\"faltas\":1"));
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
        return campo(corpo, "id");
    }

    private static String campo(String corpo, String nome) {
        return corpo.split("\"" + nome + "\":\"", 2)[1].split("\"", 2)[0];
    }

    private static HttpResponse<String> enviar(HttpClient cliente, HttpRequest.Builder pedido)
            throws Exception {
        return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
    }
}
