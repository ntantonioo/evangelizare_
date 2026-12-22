import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import exception.AcessoNegadoException;
import model.*;
import service.SistemaEvangelizareMap;
import service.auditoria.AuditoriaServiceMap;
import service.autenticacao.AutenticacaoServiceMap;
import service.autenticacao.ResultadoDoLogin;
import service.autenticacao.ResultadoDoLogin.Situacao;

// entrar no sistema: bloqueio por senhas erradas, registro de ações e respostas que não revelam contas
class AutenticacaoServiceMapTest {

    static {
        // deixa o hash de senha rapido nos testes (so afeta esta execucao)
        System.setProperty("evangelizare.hash.iteracoes", "1000");
    }

    private RelogioMutavel relogio;
    private SistemaEvangelizareMap sistema;
    private AuditoriaServiceMap auditoria;
    private AutenticacaoServiceMap login;
    private Administrador admin;
    private Catequista maria;

    @BeforeEach
    void setUp() {
        relogio = new RelogioMutavel("2026-11-02T10:00:00Z");
        sistema = new SistemaEvangelizareMap(relogio);
        auditoria = new AuditoriaServiceMap(sistema, relogio);
        login = new AutenticacaoServiceMap(sistema, auditoria, relogio, 5, Duration.ofMinutes(15), 100);

        admin = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        sistema.cadastrarAdministradorInicial(admin);

        // a senha de um catequista novo é o código de primeiro acesso
        maria = catequista("CAT001", "Maria Souza", "maria.souza");
    }

    private Catequista catequista(String id, String nome, String loginDaPessoa) {
        Catequista c = new Catequista(id, nome, "83988880000", 40, "senha123", "2015");
        c.setLogin(loginDaPessoa);
        sistema.cadastrarCatequista(c, admin);

        return (Catequista) sistema.pesquisarUsuarioPorLogin(loginDaPessoa);
    }

    private List<RegistroDeAuditoria> registros() {
        return auditoria.listarRegistros();
    }

    private RegistroDeAuditoria ultimo() {
        return registros().get(registros().size() - 1);
    }

    private List<AcaoAuditada> acoes() {
        return registros().stream().map(RegistroDeAuditoria::getAcao).collect(Collectors.toList());
    }

    private void errar(String loginDigitado, int vezes) {
        for (int i = 0; i < vezes; i++) {
            login.entrar(loginDigitado, "SenhaErrada" + i);
        }
    }

    @Nested
    @DisplayName("Entrar")
    class Entrar {

        @Test
        @DisplayName("com a senha certa: entra, e o registro anota o login")
        void entra() {
            ResultadoDoLogin r = login.entrar("ADM001", "admin1234");

            assertTrue(r.isEntrou());
            assertSame(admin, r.getUsuario(), "é o usuário cadastrado, não uma cópia");
            assertFalse(r.isTrocaDeSenhaObrigatoria());

            RegistroDeAuditoria linha = ultimo();
            assertEquals(AcaoAuditada.LOGIN, linha.getAcao());
            assertEquals(ResultadoAuditoria.SUCESSO, linha.getResultado());
            assertEquals("ADM001", linha.getIdOperador());
            assertEquals("Administrador", linha.getNomeOperador());
            assertEquals("ADMINISTRADOR", linha.getPerfilOperador());
        }

        @Test
        @DisplayName("maiúsculas e espaços no login não atrapalham")
        void loginTolerante() {
            assertTrue(login.entrar("  adm001  ", "admin1234").isEntrou());
            assertTrue(login.entrar("ADM001", "admin1234").isEntrou());
        }

        @Test
        @DisplayName("com o código de primeiro acesso: entra, mas precisa trocar a senha")
        void primeiroAcesso() {
            ResultadoDoLogin r = login.entrar("maria.souza", "senha123");

            assertTrue(r.isEntrou());
            assertTrue(r.isTrocaDeSenhaObrigatoria());
            assertSame(maria, r.getUsuario());
        }

        @Test
        @DisplayName("o código de primeiro acesso vencido (7 dias) não entra")
        void codigoVencido() {
            relogio.ir("2026-11-10T10:00:00Z"); // 8 dias depois

            ResultadoDoLogin r = login.entrar("maria.souza", "senha123");

            assertEquals(Situacao.CREDENCIAIS_INVALIDAS, r.getSituacao());
        }

        @Test
        @DisplayName("quem ainda aguarda turma não tem acesso, mesmo com o código certo")
        void semAcessoProprio() {
            Catequisando caio = new Catequisando("CQS001", "Caio Rocha", "83966660000", 11, "ZZZZ-0000", null);
            caio.setLogin("caio.rocha");
            sistema.cadastrarCatequisando(caio, admin);

            ResultadoDoLogin r = login.entrar("caio.rocha", "ZZZZ-0000");

            assertEquals(Situacao.CREDENCIAIS_INVALIDAS, r.getSituacao());
            assertNull(r.getUsuario());
        }

        @Test
        @DisplayName("login e senha vazios ou nulos são só credenciais inválidas, sem erro")
        void entradasVazias() {
            assertEquals(Situacao.CREDENCIAIS_INVALIDAS, login.entrar(null, null).getSituacao());
            assertEquals(Situacao.CREDENCIAIS_INVALIDAS, login.entrar("   ", "x").getSituacao());
            assertEquals(Situacao.CREDENCIAIS_INVALIDAS, login.entrar("ADM001", null).getSituacao());
            assertEquals(Situacao.CREDENCIAIS_INVALIDAS, login.entrar("ADM001", "").getSituacao());
        }
    }

    @Nested
    @DisplayName("Senha errada e bloqueio")
    class Bloqueio {

        @Test
        @DisplayName("senha errada: credenciais inválidas, e só o primeiro erro da sequência vai ao registro")
        void senhaErrada() {
            ResultadoDoLogin r = login.entrar("maria.souza", "errada1");

            assertEquals(Situacao.CREDENCIAIS_INVALIDAS, r.getSituacao());
            assertNull(r.getUsuario());

            RegistroDeAuditoria linha = ultimo();
            assertEquals(AcaoAuditada.LOGIN_FALHOU, linha.getAcao());
            assertEquals(ResultadoAuditoria.NEGADO, linha.getResultado());
            assertEquals("Maria Souza", linha.getNomeOperador());
            assertEquals("CATEQUISTA", linha.getPerfilOperador());

            login.entrar("maria.souza", "errada2");
            login.entrar("maria.souza", "errada3");

            assertEquals(1, registros().size(), "o segundo e o terceiro erro não geram linhas");
        }

        @Test
        @DisplayName("no quinto erro o login é bloqueado, e o bloqueio é anotado uma vez")
        void bloqueia() {
            errar("maria.souza", 4);

            ResultadoDoLogin quinto = login.entrar("maria.souza", "errada5");

            assertEquals(Situacao.BLOQUEADO, quinto.getSituacao());
            assertEquals(15, quinto.getMinutosParaDesbloqueio());
            assertEquals(List.of(AcaoAuditada.LOGIN_FALHOU, AcaoAuditada.LOGIN_BLOQUEADO), acoes());
            assertEquals("bloqueado por 15 minutos", ultimo().getDetalhe());
        }

        @Test
        @DisplayName("bloqueado, nem a senha certa entra, e as tentativas seguintes não geram linhas")
        void bloqueadoNaoEntra() {
            errar("maria.souza", 5);
            int linhas = registros().size();

            relogio.ir("2026-11-02T10:10:00Z");
            ResultadoDoLogin r = login.entrar("maria.souza", "senha123");

            assertEquals(Situacao.BLOQUEADO, r.getSituacao());
            assertEquals(5, r.getMinutosParaDesbloqueio());
            assertEquals(linhas, registros().size());
        }

        @Test
        @DisplayName("passados os 15 minutos, a senha certa volta a entrar")
        void desbloqueiaSozinho() {
            errar("maria.souza", 5);

            relogio.ir("2026-11-02T10:15:00Z");

            assertTrue(login.entrar("maria.souza", "senha123").isEntrou());
        }

        @Test
        @DisplayName("maiúsculas e espaços não escapam do bloqueio")
        void bloqueioIgnoraMaiusculas() {
            login.entrar("MARIA.SOUZA", "e1");
            login.entrar(" maria.souza ", "e2");
            login.entrar("Maria.Souza", "e3");
            login.entrar("maria.souza", "e4");
            login.entrar("maria.SOUZA ", "e5");

            assertEquals(Situacao.BLOQUEADO, login.entrar("maria.souza", "senha123").getSituacao());
        }

        @Test
        @DisplayName("acertar no meio da sequência zera a contagem")
        void acertoZera() {
            errar("ADM001", 4);

            assertTrue(login.entrar("ADM001", "admin1234").isEntrou());

            errar("ADM001", 4);

            assertTrue(login.entrar("ADM001", "admin1234").isEntrou(), "4 erros depois do acerto não bloqueiam");
        }

        @Test
        @DisplayName("o bloqueio de uma pessoa não afeta as outras")
        void pessoasIndependentes() {
            errar("maria.souza", 5);

            assertTrue(login.entrar("ADM001", "admin1234").isEntrou());
        }
    }

    @Nested
    @DisplayName("Login que não existe")
    class LoginInexistente {

        @Test
        @DisplayName("a resposta é a mesma de uma senha errada, e nada vai ao registro")
        void respostaIgual() {
            ResultadoDoLogin inexistente = login.entrar("ninguem.assim", "qualquer1");
            ResultadoDoLogin senhaErrada = login.entrar("maria.souza", "qualquer1");

            assertEquals(senhaErrada.getSituacao(), inexistente.getSituacao());
            assertNull(inexistente.getUsuario());
            assertEquals(1, registros().size(), "só a falha da conta que existe (Maria)");
            assertEquals("Maria Souza", registros().get(0).getNomeOperador());
        }

        @Test
        @DisplayName("também bloqueia depois de 5 tentativas, igual a um login que existe")
        void tambemBloqueia() {
            errar("ninguem.assim", 4);

            ResultadoDoLogin quinto = login.entrar("ninguem.assim", "x");

            assertEquals(Situacao.BLOQUEADO, quinto.getSituacao());
            assertEquals(15, quinto.getMinutosParaDesbloqueio());
            assertTrue(registros().isEmpty(), "login inventado não deixa nenhuma linha no registro");
        }

        @Test
        @DisplayName("o texto digitado como login nunca vai para o registro")
        void textoNaoVaiParaORegistro() {
            login.entrar("MinhaSenhaSecreta123", "x");
            login.entrar("maria.souza", "MinhaSenhaSecreta123");

            String tudo = registros().stream()
                    .map(r -> r.getNomeOperador() + "|" + r.getIdOperador() + "|" + r.getNomeAlvo() + "|"
                            + r.getIdAlvo() + "|" + r.getDetalhe())
                    .collect(Collectors.joining("\n"));

            assertFalse(tudo.contains("MinhaSenhaSecreta123"));
        }
    }

    @Nested
    @DisplayName("Registro de ações")
    class Registro {

        @Test
        @DisplayName("senhas digitadas, certas ou erradas, nunca entram no registro")
        void semSenhas() {
            login.entrar("ADM001", "admin1234");
            login.entrar("maria.souza", "SegredoErrado987");
            errar("maria.souza", 5);
            login.entrar("maria.souza", "senha123");

            String tudo = registros().stream()
                    .map(r -> String.join("|", r.getAcao().name(), String.valueOf(r.getNomeOperador()),
                            String.valueOf(r.getDetalhe())))
                    .collect(Collectors.joining("\n"));

            for (String segredo : List.of("admin1234", "SegredoErrado987", "senha123", "SenhaErrada")) {
                assertFalse(tudo.contains(segredo), "não pode conter: " + segredo);
            }
        }

        @Test
        @DisplayName("o limite por hora segura só o registro; o bloqueio continua valendo")
        void limiteDoRegistro() {
            AutenticacaoServiceMap limitado =
                    new AutenticacaoServiceMap(sistema, auditoria, relogio, 5, Duration.ofMinutes(15), 3);
            catequista("CAT002", "João Pereira", "joao.pereira");
            catequista("CAT003", "Rosa Lima", "rosa.lima");
            catequista("CAT004", "Lia Matos", "lia.matos");

            limitado.entrar("maria.souza", "x");
            limitado.entrar("joao.pereira", "x");
            limitado.entrar("rosa.lima", "x");
            limitado.entrar("lia.matos", "x"); // quarta falha da hora: fica fora do registro

            assertEquals(3, registros().size());

            // o bloqueio de quem errou cinco vezes não depende do registro
            for (int i = 0; i < 4; i++) {
                limitado.entrar("lia.matos", "x");
            }

            assertEquals(Situacao.BLOQUEADO, limitado.entrar("lia.matos", "senha123").getSituacao());
            assertEquals(3, registros().size(), "continua cheio");

            relogio.ir("2026-11-02T11:01:00Z"); // a hora seguinte
            limitado.entrar("maria.souza", "y");

            RegistroDeAuditoria linha = ultimo();
            assertEquals(AcaoAuditada.LOGIN_FALHOU, linha.getAcao());
            assertTrue(linha.getDetalhe().contains("não registrados"), linha.getDetalhe());
        }

        @Test
        @DisplayName("sair anota a saída; sem usuário ou com usuário que não existe, não faz nada")
        void sair() {
            login.sair(maria);

            assertEquals(AcaoAuditada.LOGOUT, ultimo().getAcao());
            assertEquals("Maria Souza", ultimo().getNomeOperador());

            int linhas = registros().size();

            login.sair(null);
            login.sair(new Catequista("CAT999", "Intrusa", "83900000000", 30, "senha123", "2020"));
            login.sair(new Catequista("CAT001", "Maria Souza", "83988880000", 40, "senha123", "2015")); // cópia

            assertEquals(linhas, registros().size());
        }
    }

    @Nested
    @DisplayName("Desbloquear")
    class Desbloquear {

        @Test
        @DisplayName("o administrador libera um login bloqueado, e a ação é anotada")
        void administradorLibera() {
            errar("maria.souza", 5);
            assertEquals(Situacao.BLOQUEADO, login.entrar("maria.souza", "senha123").getSituacao());

            login.desbloquearAcesso("maria.souza", admin);

            assertEquals(AcaoAuditada.DESBLOQUEAR_ACESSO, ultimo().getAcao());
            assertEquals("Administrador", ultimo().getNomeOperador());
            assertEquals("Maria Souza", ultimo().getNomeAlvo());
            assertEquals(ResultadoAuditoria.SUCESSO, ultimo().getResultado());
            assertTrue(login.entrar("maria.souza", "senha123").isEntrou());
        }

        @Test
        @DisplayName("quem não é administrador não consegue, e a tentativa fica registrada")
        void outrosNaoConseguem() {
            errar("maria.souza", 5);

            assertThrows(AcessoNegadoException.class, () -> login.desbloquearAcesso("maria.souza", maria));
            assertEquals(ResultadoAuditoria.NEGADO, ultimo().getResultado());
            assertEquals(AcaoAuditada.DESBLOQUEAR_ACESSO, ultimo().getAcao());

            assertThrows(AcessoNegadoException.class, () -> login.desbloquearAcesso("maria.souza", null));

            assertEquals(Situacao.BLOQUEADO, login.entrar("maria.souza", "senha123").getSituacao());
        }

        @Test
        @DisplayName("uma cópia do administrador (mesmo ID, outro objeto) também não consegue")
        void copiaNaoConsegue() {
            errar("maria.souza", 5);
            Administrador copia = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");

            assertThrows(AcessoNegadoException.class, () -> login.desbloquearAcesso("maria.souza", copia));
        }

        @Test
        @DisplayName("desbloquear um login que não existe não dá erro e não deixa registro")
        void loginInexistente() {
            errar("ninguem.assim", 5);
            int linhas = registros().size();

            assertDoesNotThrow(() -> login.desbloquearAcesso("ninguem.assim", admin));

            assertEquals(linhas, registros().size());
            assertEquals(Situacao.CREDENCIAIS_INVALIDAS, login.entrar("ninguem.assim", "x").getSituacao());
        }
    }

    @Nested
    @DisplayName("Usuário da sessão")
    class UsuarioDaSessao {

        @Test
        @DisplayName("acha o usuário cadastrado pelo ID, e devolve nulo se não existe")
        void achaPeloId() {
            assertSame(maria, login.pesquisarUsuarioDaSessao("CAT001"));
            assertSame(admin, login.pesquisarUsuarioDaSessao("ADM001"));
            assertNull(login.pesquisarUsuarioDaSessao("NAO-EXISTE"));
            assertNull(login.pesquisarUsuarioDaSessao(null));
        }

        @Test
        @DisplayName("quem foi removido do sistema deixa de ser achado")
        void removidoSome() {
            Catequista rosa = catequista("CAT003", "Rosa Lima", "rosa.lima");
            assertNotNull(login.pesquisarUsuarioDaSessao("CAT003"));

            sistema.removerCatequista("CAT003", admin);

            assertNull(login.pesquisarUsuarioDaSessao("CAT003"));
        }
    }
}
