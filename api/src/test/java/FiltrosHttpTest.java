import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.descriptor.web.FilterDef;
import org.apache.tomcat.util.descriptor.web.FilterMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import api.seguranca.FiltroDeCabecalhos;
import api.seguranca.FiltroDeOrigem;
import api.seguranca.FiltroDeSessao;
import api.seguranca.PoliticaDeSessao;
import api.seguranca.RespostasJson;
import api.seguranca.SessaoDoUsuario;
import api.seguranca.VerificadorDeOrigem;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import model.*;
import service.SistemaEvangelizareMap;
import service.auditoria.AuditoriaServiceMap;
import service.autenticacao.AutenticacaoServiceMap;

// Os filtros de segurança por HTTP de verdade: um Tomcat embutido, os três filtros na ordem
// real (cabeçalhos, origem, sessão) e um servlet de teste no lugar dos controladores.
class FiltrosHttpTest {

    static {
        // deixa o hash de senha rapido nos testes (so afeta esta execucao)
        System.setProperty("evangelizare.hash.iteracoes", "1000");
        Logger.getLogger("org.apache").setLevel(Level.WARNING);
        Logger.getLogger("").setLevel(Level.WARNING);
    }

    @TempDir
    Path pasta;

    private Tomcat tomcat;
    private int porta;
    private RelogioDeTeste relogio;
    private SistemaEvangelizareMap sistema;
    private AutenticacaoServiceMap autenticacao;
    private Administrador admin;
    private HttpClient navegador;

    private record Resposta(int status, String corpo, java.net.http.HttpHeaders cabecalhos) {
        String cabecalho(String nome) {
            return cabecalhos.firstValue(nome).orElse(null);
        }
    }

    @BeforeEach
    void iniciar() throws Exception {
        relogio = new RelogioDeTeste("2026-11-02T10:00:00Z");
        sistema = new SistemaEvangelizareMap(relogio);
        autenticacao = new AutenticacaoServiceMap(sistema, new AuditoriaServiceMap(sistema, relogio));

        admin = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        sistema.cadastrarAdministradorInicial(admin);

        // a senha de uma catequista nova é o código de primeiro acesso (senha provisória)
        sistema.cadastrarCatequista(
                new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015"), admin);

        tomcat = new Tomcat();
        tomcat.setBaseDir(pasta.toString());
        tomcat.setPort(0);
        tomcat.getConnector();

        Context contexto = tomcat.addContext("", pasta.toString());

        Tomcat.addServlet(contexto, "teste", new ServletDeTeste());
        contexto.addServletMappingDecoded("/*", "teste");

        // a ordem de montagem é a mesma do site: cabeçalhos, origem, sessão
        adicionarFiltro(contexto, "cabecalhos", new FiltroDeCabecalhos());
        adicionarFiltro(contexto, "origem", new FiltroDeOrigem(new VerificadorDeOrigem(List.of())));
        adicionarFiltro(contexto, "sessao", new FiltroDeSessao(autenticacao, new PoliticaDeSessao(), relogio));

        tomcat.start();
        porta = tomcat.getConnector().getLocalPort();

        navegador = novoNavegador();
    }

    @AfterEach
    void parar() throws Exception {
        tomcat.stop();
        tomcat.destroy();
    }

    private static void adicionarFiltro(Context contexto, String nome, Filter filtro) {
        FilterDef definicao = new FilterDef();
        definicao.setFilterName(nome);
        definicao.setFilter(filtro);
        contexto.addFilterDef(definicao);

        FilterMap mapa = new FilterMap();
        mapa.setFilterName(nome);
        mapa.addURLPattern("/*");
        contexto.addFilterMap(mapa);
    }

    // o servlet de teste: faz o papel do login e devolve quem o filtro de sessão conferiu
    private class ServletDeTeste extends HttpServlet {
        @Override
        protected void service(HttpServletRequest pedido, HttpServletResponse resposta) throws IOException {
            String caminho = pedido.getRequestURI();
            String metodo = pedido.getMethod();

            resposta.setContentType("application/json");
            resposta.setCharacterEncoding("UTF-8");

            if (caminho.equals("/api/sessao") && metodo.equals("POST")) {
                Usuario usuario = autenticacao.pesquisarUsuarioDaSessao(pedido.getHeader("X-Id"));
                SessaoDoUsuario.iniciar(pedido, usuario, relogio);
                resposta.getWriter().write("{\"entrou\":true}");
                return;
            }

            if (caminho.equals("/api/sessao") && metodo.equals("DELETE")) {
                SessaoDoUsuario.encerrar(pedido);
                resposta.getWriter().write("{\"saiu\":true}");
                return;
            }

            Usuario usuario = SessaoDoUsuario.usuarioAtual(pedido);

            resposta.getWriter().write("{\"alcancouOServlet\":true,\"metodo\":" + RespostasJson.texto(metodo)
                    + ",\"usuario\":" + (usuario == null ? "null" : RespostasJson.texto(usuario.getId())) + "}");
        }
    }

    private static HttpClient novoNavegador() {
        return HttpClient.newBuilder()
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .build();
    }

    private String origemDoSite() {
        return "http://localhost:" + porta;
    }

    private Resposta enviar(HttpClient cliente, String metodo, String caminho, String corpo,
                            Map<String, String> cabecalhos) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(origemDoSite() + caminho))
                .method(metodo, corpo == null ? BodyPublishers.noBody() : BodyPublishers.ofString(corpo));

        cabecalhos.forEach(b::header);

        HttpResponse<String> r = cliente.send(b.build(), HttpResponse.BodyHandlers.ofString());

        return new Resposta(r.statusCode(), r.body(), r.headers());
    }

    private Resposta get(String caminho) throws Exception {
        return enviar(navegador, "GET", caminho, null, Map.of());
    }

    // um POST como o site faria: do próprio site, em JSON
    private Resposta postJson(HttpClient cliente, String caminho, Map<String, String> extras) throws Exception {
        Map<String, String> cabecalhos = new java.util.HashMap<>(extras);
        cabecalhos.put("Origin", origemDoSite());
        cabecalhos.put("Content-Type", "application/json");

        return enviar(cliente, "POST", caminho, "{}", cabecalhos);
    }

    private Resposta entrar(HttpClient cliente, String idDoUsuario) throws Exception {
        return postJson(cliente, "/api/sessao", Map.of("X-Id", idDoUsuario));
    }

    // =====================================================================

    @Nested
    @DisplayName("Cabeçalhos de segurança")
    class Cabecalhos {

        @Test
        @DisplayName("todas as respostas, da página e da API, trazem os cabeçalhos de segurança")
        void emTodasAsRespostas() throws Exception {
            for (String caminho : List.of("/index.html", "/api/sessao", "/api/qualquer")) {
                Resposta r = get(caminho);

                assertEquals("nosniff", r.cabecalho("X-Content-Type-Options"), caminho);
                assertEquals("DENY", r.cabecalho("X-Frame-Options"), caminho);
                assertEquals("same-origin", r.cabecalho("Referrer-Policy"), caminho);
                assertTrue(r.cabecalho("Content-Security-Policy").contains("default-src 'self'"), caminho);
                assertTrue(r.cabecalho("Content-Security-Policy").contains("frame-ancestors 'none'"), caminho);
                assertNotNull(r.cabecalho("Permissions-Policy"), caminho);
            }
        }

        @Test
        @DisplayName("respostas da API não ficam guardadas em cache; as da página não são afetadas")
        void semCacheNaApi() throws Exception {
            assertEquals("no-store", get("/api/sessao").cabecalho("Cache-Control"));
            assertNull(get("/index.html").cabecalho("Cache-Control"));
        }

        @Test
        @DisplayName("sem HTTPS o cabeçalho HSTS não é enviado (só vale em conexão segura)")
        void semHstsEmHttp() throws Exception {
            assertNull(get("/index.html").cabecalho("Strict-Transport-Security"));
        }
    }

    @Nested
    @DisplayName("Origem do pedido")
    class Origem {

        @Test
        @DisplayName("pedido que altera dados vindo de outro site é bloqueado antes de chegar à aplicação")
        void outroSite() throws Exception {
            Resposta r = enviar(navegador, "POST", "/api/outra", "{}", Map.of(
                    "Origin", "https://site-malicioso.exemplo", "Content-Type", "application/json"));

            assertEquals(403, r.status());
            assertTrue(r.corpo().contains("ORIGEM_NAO_PERMITIDA"));
            assertFalse(r.corpo().contains("alcancouOServlet"), "a aplicação nem foi chamada");
        }

        @Test
        @DisplayName("o bloqueio de origem vale mesmo para quem não entrou (vem antes da sessão)")
        void origemVemAntesDaSessao() throws Exception {
            Resposta r = enviar(navegador, "DELETE", "/api/outra", null, Map.of("Origin", "https://mal.exemplo"));

            assertEquals(403, r.status());
        }

        @Test
        @DisplayName("sem Origin, o Sec-Fetch-Site 'cross-site' também é bloqueado")
        void secFetchSite() throws Exception {
            Resposta r = enviar(navegador, "POST", "/api/outra", "{}", Map.of(
                    "Sec-Fetch-Site", "cross-site", "Content-Type", "application/json"));

            assertEquals(403, r.status());
        }

        @Test
        @DisplayName("Origin 'null' (página isolada) é bloqueado")
        void origemNula() throws Exception {
            Resposta r = enviar(navegador, "POST", "/api/outra", "{}", Map.of(
                    "Origin", "null", "Content-Type", "application/json"));

            assertEquals(403, r.status());
        }

        @Test
        @DisplayName("consulta (GET) de qualquer origem passa pelo filtro de origem")
        void consultaDeOutraOrigem() throws Exception {
            Resposta r = enviar(navegador, "GET", "/api/sessao", null, Map.of("Origin", "https://mal.exemplo"));

            assertEquals(200, r.status());
        }

        @Test
        @DisplayName("o próprio site passa; cliente que não é navegador (sem Origin) também passa pelo filtro")
        void proprioSite() throws Exception {
            assertEquals(200, postJson(navegador, "/api/sessao", Map.of("X-Id", "ADM001")).status());
            assertEquals(200, enviar(novoNavegador(), "POST", "/api/sessao", "{}", Map.of(
                    "Content-Type", "application/json", "X-Id", "ADM001")).status());
        }

        @Test
        @DisplayName("corpo que não é JSON (formulário, texto) é recusado com 415")
        void corpoNaoJson() throws Exception {
            for (String tipo : List.of("text/plain", "application/x-www-form-urlencoded", "multipart/form-data")) {
                Resposta r = enviar(navegador, "POST", "/api/sessao", "a=1", Map.of(
                        "Origin", origemDoSite(), "Content-Type", tipo, "X-Id", "ADM001"));

                assertEquals(415, r.status(), tipo);
                assertTrue(r.corpo().contains("TIPO_NAO_SUPORTADO"), tipo);
            }

            Resposta semTipo = enviar(navegador, "POST", "/api/sessao", "a=1", Map.of(
                    "Origin", origemDoSite(), "X-Id", "ADM001"));
            assertEquals(415, semTipo.status());
        }

        @Test
        @DisplayName("JSON com charset passa, e pedido sem corpo não precisa de tipo")
        void jsonComCharsetESemCorpo() throws Exception {
            assertEquals(200, enviar(navegador, "POST", "/api/sessao", "{}", Map.of(
                    "Origin", origemDoSite(), "Content-Type", "application/json; charset=UTF-8",
                    "X-Id", "ADM001")).status());

            assertEquals(200, enviar(navegador, "DELETE", "/api/sessao", null, Map.of(
                    "Origin", origemDoSite())).status());
        }

        @Test
        @DisplayName("fora da API (a página) não há conferência de origem")
        void foraDaApi() throws Exception {
            Resposta r = enviar(navegador, "POST", "/formulario", "a=1", Map.of(
                    "Origin", "https://mal.exemplo", "Content-Type", "text/plain"));

            assertEquals(200, r.status());
            assertTrue(r.corpo().contains("alcancouOServlet"));
        }
    }

    @Nested
    @DisplayName("Sessão")
    class Sessao {

        @Test
        @DisplayName("sem sessão, uma rota protegida responde 401")
        void semSessao() throws Exception {
            Resposta r = get("/api/protegida");

            assertEquals(401, r.status());
            assertTrue(r.corpo().contains("NAO_AUTENTICADO"));
            assertFalse(r.corpo().contains("alcancouOServlet"));
        }

        @Test
        @DisplayName("as rotas de entrar, ver quem está entrado e sair são abertas")
        void rotasAbertas() throws Exception {
            Resposta quem = get("/api/sessao");
            assertEquals(200, quem.status());
            assertTrue(quem.corpo().contains("\"usuario\":null"));

            assertEquals(200, enviar(navegador, "DELETE", "/api/sessao", null,
                    Map.of("Origin", origemDoSite())).status());
        }

        @Test
        @DisplayName("depois de entrar, a rota protegida responde, e o servlet recebe o usuário já conferido")
        void entrarAbreAcesso() throws Exception {
            assertEquals(200, entrar(navegador, "ADM001").status());

            Resposta r = get("/api/protegida");

            assertEquals(200, r.status());
            assertTrue(r.corpo().contains("\"usuario\":\"ADM001\""), r.corpo());
        }

        @Test
        @DisplayName("o cookie da sessão é HttpOnly (o JavaScript do site não consegue ler)")
        void cookieHttpOnly() throws Exception {
            Resposta r = entrar(navegador, "ADM001");

            String cookie = r.cabecalho("Set-Cookie");

            assertNotNull(cookie);
            assertTrue(cookie.startsWith("JSESSIONID="), cookie);
            assertTrue(cookie.contains("HttpOnly"), cookie);
        }

        @Test
        @DisplayName("ninguém ganha sessão só de visitar: sessão é criada apenas no login")
        void semSessaoAnonima() throws Exception {
            assertNull(get("/index.html").cabecalho("Set-Cookie"));
            assertNull(get("/api/sessao").cabecalho("Set-Cookie"));
            assertNull(get("/api/protegida").cabecalho("Set-Cookie"));
        }

        @Test
        @DisplayName("sair encerra a sessão: a mesma sessão não vale mais")
        void sair() throws Exception {
            String cookie = entrar(navegador, "ADM001").cabecalho("Set-Cookie").split(";")[0];

            enviar(navegador, "DELETE", "/api/sessao", null, Map.of("Origin", origemDoSite()));

            assertEquals(401, get("/api/protegida").status());
            assertEquals(401, enviar(novoNavegador(), "GET", "/api/protegida", null,
                    Map.of("Cookie", cookie)).status(), "nem reaproveitando o cookie antigo");
        }

        @Test
        @DisplayName("entrar de novo troca o ID da sessão, e o ID antigo deixa de valer (fixação de sessão)")
        void fixacaoDeSessao() throws Exception {
            String antigo = entrar(navegador, "ADM001").cabecalho("Set-Cookie").split(";")[0];

            Resposta segundaEntrada = entrar(navegador, "ADM001");
            String novo = segundaEntrada.cabecalho("Set-Cookie").split(";")[0];

            assertNotEquals(antigo, novo);
            assertEquals(401, enviar(novoNavegador(), "GET", "/api/protegida", null,
                    Map.of("Cookie", antigo)).status(), "o ID antigo não serve");
            assertEquals(200, enviar(novoNavegador(), "GET", "/api/protegida", null,
                    Map.of("Cookie", novo)).status());
        }

        @Test
        @DisplayName("um cookie de sessão inventado não vale")
        void cookieInventado() throws Exception {
            Resposta r = enviar(novoNavegador(), "GET", "/api/protegida", null,
                    Map.of("Cookie", "JSESSIONID=0123456789ABCDEF0123456789ABCDEF"));

            assertEquals(401, r.status());
        }

        @Test
        @DisplayName("a sessão vence 8 horas depois da entrada, mesmo em uso")
        void vence() throws Exception {
            entrar(navegador, "ADM001");

            relogio.ir("2026-11-02T17:59:00Z");
            assertEquals(200, get("/api/protegida").status(), "antes das 8 horas, vale");

            relogio.ir("2026-11-02T18:00:00Z");
            assertEquals(401, get("/api/protegida").status(), "às 8 horas em ponto, venceu");

            relogio.ir("2026-11-02T10:30:00Z");
            assertEquals(401, get("/api/protegida").status(), "e a sessão vencida foi encerrada de vez");
        }

        @Test
        @DisplayName("quem foi removido do sistema perde a sessão no pedido seguinte")
        void usuarioRemovido() throws Exception {
            sistema.cadastrarCatequista(
                    new Catequista("CAT002", "João Pereira", "83988880002", 35, "senha123", "2019"), admin);
            entrar(navegador, "CAT002");
            autenticacao.pesquisarUsuarioDaSessao("CAT002").setSenhaProvisoria(false);
            assertEquals(200, get("/api/protegida").status());

            sistema.removerCatequista("CAT002", admin);

            assertEquals(401, get("/api/protegida").status());
        }
    }

    @Nested
    @DisplayName("Primeiro acesso (senha provisória)")
    class PrimeiroAcesso {

        @Test
        @DisplayName("com o código de primeiro acesso só dá para ver a sessão, trocar a senha e sair")
        void soTrocaASenha() throws Exception {
            assertEquals(200, entrar(navegador, "CAT001").status());

            Resposta bloqueada = get("/api/protegida");
            assertEquals(403, bloqueada.status());
            assertTrue(bloqueada.corpo().contains("TROCA_DE_SENHA_OBRIGATORIA"));
            assertFalse(bloqueada.corpo().contains("alcancouOServlet"));

            Resposta quem = get("/api/sessao");
            assertEquals(200, quem.status());
            assertTrue(quem.corpo().contains("\"usuario\":\"CAT001\""), quem.corpo());

            Resposta troca = enviar(navegador, "PUT", "/api/usuario/senha", "{}", Map.of(
                    "Origin", origemDoSite(), "Content-Type", "application/json"));
            assertEquals(200, troca.status());
            assertTrue(troca.corpo().contains("alcancouOServlet"));

            assertEquals(200, enviar(navegador, "DELETE", "/api/sessao", null,
                    Map.of("Origin", origemDoSite())).status());
        }

        @Test
        @DisplayName("depois de criar a própria senha, o acesso se libera sem entrar de novo")
        void liberaDepoisDaTroca() throws Exception {
            entrar(navegador, "CAT001");
            assertEquals(403, get("/api/protegida").status());

            autenticacao.pesquisarUsuarioDaSessao("CAT001").setSenhaProvisoria(false);

            assertEquals(200, get("/api/protegida").status());
        }

        @Test
        @DisplayName("outros métodos nas rotas de troca de senha e de sessão continuam bloqueados")
        void soOsMetodosCertos() throws Exception {
            entrar(navegador, "CAT001");

            assertEquals(403, enviar(navegador, "GET", "/api/usuario/senha", null, Map.of()).status());
            assertEquals(403, enviar(navegador, "POST", "/api/usuario/senha", "{}", Map.of(
                    "Origin", origemDoSite(), "Content-Type", "application/json")).status());
            assertEquals(403, enviar(navegador, "PUT", "/api/sessao/outra", "{}", Map.of(
                    "Origin", origemDoSite(), "Content-Type", "application/json")).status());
        }
    }
}
