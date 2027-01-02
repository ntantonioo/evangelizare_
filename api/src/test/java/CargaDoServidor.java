import api.ApiApplication;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.Executors;
import model.*;
import org.springframework.boot.SpringApplication;
import service.SistemaEvangelizare;

// Teste de capacidade. Não é um teste do JUnit: rode o main pelo IntelliJ.
// Usa um banco temporário com dados fictícios; o banco de verdade não é tocado.
public class CargaDoServidor {

    static final int ALUNOS = 290, TURMAS = 10, SIMULTANEOS = 50, VOLTAS = 10;
    static final String SENHA = "senha12345";
    static final Map<String, List<Long>> TEMPOS = new ConcurrentSkipListMap<>();
    static final List<String> ERROS = Collections.synchronizedList(new ArrayList<>());
    static final HttpClient CLIENTE = HttpClient.newHttpClient();
    static String base;

    public static void main(String[] args) throws Exception {
        Path pasta = Files.createTempDirectory("carga");
        try (var contexto = SpringApplication.run(ApiApplication.class, "--server.port=0",
                "--evangelizare.banco=" + pasta.resolve("carga.db"), "--logging.level.root=warn")) {
            base = "http://127.0.0.1:" + contexto.getEnvironment().getProperty("local.server.port");
            System.out.println("Criando 300 contas fictícias (pode levar alguns minutos)...");
            povoar(contexto.getBean(SistemaEvangelizare.class));

            System.out.println("Publicando 20 notícias...");
            String admin = entrar("ADM001", "admin1234");
            for (int i = 0; i < 20; i++) {
                pedir("5. publicar notícia", "/api/noticias", admin,
                        "{\"titulo\":\"Aviso " + i + "\",\"conteudo\":\"Texto\",\"tipo\":\"AVISO\"}");
            }

            System.out.println("Simulando " + SIMULTANEOS + " pessoas ao mesmo tempo...");
            long inicio = System.nanoTime();
            var executor = Executors.newFixedThreadPool(SIMULTANEOS);
            for (int i = 0; i < SIMULTANEOS; i++) {
                String login = "aluno" + i;
                executor.submit(() -> usar(login));
            }
            executor.shutdown();
            executor.awaitTermination(30, java.util.concurrent.TimeUnit.MINUTES);
            relatorio((System.nanoTime() - inicio) / 1e9);
        }
    }

    static void povoar(SistemaEvangelizare sistema) throws Exception {
        Administrador admin = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        sistema.cadastrarAdministradorInicial(admin);
        List<Turma> turmas = new ArrayList<>();
        for (int i = 0; i < TURMAS; i++) {
            Catequista c = new Catequista("cat" + i, "Catequista " + i, "83999999999", 30, SENHA, "2020");
            c.setLogin("catequista" + i);
            sistema.cadastrarCatequista(c, admin);
            Turma t = new Turma("turma" + i, "Turma " + i, TipoTurma.CRISMA_ADULTO, c);
            sistema.cadastrarTurma(t, admin);
            turmas.add(t);
        }
        for (int i = 0; i < ALUNOS; i++) {
            Catequisando a = new Catequisando("al" + i, "Aluno " + i, "83999999999", 20,
                    SENHA, turmas.get(i % TURMAS));
            a.setLogin("aluno" + i);
            sistema.cadastrarCatequisando(a, admin);
            a.setSenhaProvisoria(false);
        }
    }

    // Uma pessoa: entra e navega pelas telas, com meio segundo entre uma volta e outra.
    static void usar(String login) {
        try {
            String cookie = entrar(login, SENHA);
            for (int i = 0; i < VOLTAS; i++) {
                pedir("2. notícias", "/api/noticias", cookie, null);
                pedir("3. turmas", "/api/turmas", cookie, null);
                pedir("4. perfil", "/api/perfil", cookie, null);
                Thread.sleep(500);
            }
        } catch (Exception erro) {
            ERROS.add(login + ": " + erro);
        }
    }

    static String entrar(String login, String senha) throws Exception {
        return pedir("1. login", "/api/sessao", null,
                "{\"login\":\"" + login + "\",\"senha\":\"" + senha + "\"}")
                .headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
    }

    static HttpResponse<String> pedir(String nome, String caminho, String cookie, String json)
            throws Exception {
        var pedido = HttpRequest.newBuilder(URI.create(base + caminho)).timeout(Duration.ofSeconds(120));
        if (cookie != null) {
            pedido.header("Cookie", cookie);
        }
        if (json != null) {
            pedido.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json));
        }
        long inicio = System.nanoTime();
        var resposta = CLIENTE.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
        TEMPOS.computeIfAbsent(nome, k -> Collections.synchronizedList(new ArrayList<>()))
                .add((System.nanoTime() - inicio) / 1_000_000);
        if (resposta.statusCode() >= 300) {
            ERROS.add(nome + ": status " + resposta.statusCode());
        }
        return resposta;
    }

    static void relatorio(double segundos) {
        System.out.printf("%n===== RESULTADO (%.1f s) =====%n", segundos);
        System.out.println("operação             pedidos  mediana  95% até   pior (ms)");
        TEMPOS.forEach((nome, lista) -> {
            List<Long> t = lista.stream().sorted().toList();
            System.out.printf("%-20s %7d %8d %8d %8d%n", nome, t.size(), t.get(t.size() / 2),
                    t.get((int) (t.size() * 0.95)), t.get(t.size() - 1));
        });
        System.out.println("Erros: " + ERROS.size());
        ERROS.stream().limit(5).forEach(System.out::println);
    }
}
