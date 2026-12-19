import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import exception.AcessoNegadoException;
import model.*;
import service.SistemaEvangelizareMap;

/**
 * Permissões por operação, conferidas pelo próprio serviço (e não pelas telas).
 *
 * Administrador e coordenador mexem em tudo. O catequista só mexe nos catequisandos
 * da turma dele. Catequisando e responsável não alteram dados.
 */
class SistemaEvangelizareMapPermissoesTest {

    static {
        // Deixa o hash de senha rápido nos testes (só afeta esta execução).
        System.setProperty("evangelizare.hash.iteracoes", "1000");
    }

    private static final Clock RELOGIO =
            Clock.fixed(Instant.parse("2026-11-04T12:00:00Z"), ZoneOffset.UTC);

    private SistemaEvangelizareMap sistema;
    private Administrador admin;
    private Catequista coordenador, maria, joao, lia, rosa;
    private Turma infantil, jovem;
    private Catequisando ana, beto, caio;
    private Responsavel paula, jose;

    @BeforeEach
    void setUp() {
        sistema = new SistemaEvangelizareMap(RELOGIO);

        admin = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        sistema.cadastrarAdministradorInicial(admin);

        coordenador = new Catequista("CAT000", "Antonio Silva", "83988880000", 45, "senha123", "2012");
        maria = new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015");
        joao = new Catequista("CAT002", "João Pereira", "83988880002", 35, "senha123", "2019");
        lia = new Catequista("CAT004", "Lia Matos", "83988880004", 29, "senha123", "2021");
        rosa = new Catequista("CAT003", "Rosa Lima", "83988880003", 50, "senha123", "2010");

        for (Catequista c : List.of(coordenador, maria, joao, lia, rosa)) {
            sistema.cadastrarCatequista(c, admin);
        }
        sistema.definirCoordenador("CAT000", true, admin);

        infantil = new Turma("INF-01", TipoTurma.CATEQUESE, maria);
        jovem = new Turma("CJ-01", TipoTurma.CRISMA_JOVEM, joao);
        jovem.adicionarCatequista(lia); // turma com dois catequistas
        sistema.cadastrarTurma(infantil, admin);
        sistema.cadastrarTurma(jovem, admin);

        paula = new Responsavel("RESP-PAULA", "Paula Lima", "83977770000", 40, "K7M2-9QXA");
        paula.setLogin("paula.lima");
        jose = new Responsavel("RESP-JOSE", "José Alves", "83977771111", 42, "K7M2-9QXB");
        jose.setLogin("jose.alves");

        ana = new Catequisando("CQS001", "Ana Clara", "83966660001", 9, "ZZZZ-0001", infantil);
        ana.setLogin("ana.clara");
        ana.adicionarResponsavel(paula, "Mãe");
        sistema.cadastrarCatequisando(ana, admin);

        beto = new Catequisando("CQS002", "Beto Alves", "83966660002", 16, "ZZZZ-0002", jovem);
        beto.setLogin("beto.alves");
        beto.adicionarResponsavel(jose, "Pai");
        sistema.cadastrarCatequisando(beto, admin);

        caio = new Catequisando("CQS003", "Caio Rocha", "83966660003", 11, "ZZZZ-0003", null);
        caio.setLogin("caio.rocha");
        sistema.cadastrarCatequisando(caio, admin);
    }

    private static Catequisando novo(String id, String login, Turma turma, Responsavel responsavel) {
        Catequisando c = new Catequisando(id, "Novo " + id, "83955550000", 10, "ZZZZ-9999", turma);
        c.setLogin(login);
        if (responsavel != null) {
            c.adicionarResponsavel(responsavel, "Mãe");
        }
        return c;
    }

    // As operações que só o administrador (ou coordenador) pode pedir, para um operador qualquer.
    private List<Executable> operacoesDeAdministrador(Usuario op) {
        List<Executable> ops = new ArrayList<>();
        ops.add(() -> sistema.cadastrarAdministrador(
                new Administrador("ADM002", "Outro Admin", "83911110000", 30, "outra1234"), op));
        ops.add(() -> sistema.cadastrarCatequista(
                new Catequista("CAT009", "Nova", "83900000009", 30, "senha123", "2024"), op));
        ops.add(() -> sistema.atualizarCatequista("CAT001", "83900001111", 41, "2014", op));
        ops.add(() -> sistema.removerCatequista("CAT003", op));
        ops.add(() -> sistema.transferirCatequista("CAT003", "INF-01", op));
        ops.add(() -> sistema.cadastrarTurma(new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa), op));
        ops.add(() -> sistema.editarTurma(new Turma("INF-01", TipoTurma.CATEQUESE, maria), op));
        ops.add(() -> sistema.removerTurma("INF-01", op));
        ops.add(() -> sistema.transferirCatequisando("CQS003", "CJ-01", op));
        return ops;
    }

    private void assertNadaMudou() {
        assertNull(sistema.pesquisarUsuarioPorId("ADM002", admin));
        assertNull(sistema.pesquisarUsuarioPorId("CAT009", admin));
        assertEquals("83988880001", sistema.pesquisarCatequistaPorId("CAT001", admin).getTelefone());
        assertNotNull(sistema.pesquisarCatequistaPorId("CAT003", admin));
        assertDoesNotThrow(() -> sistema.pesquisarTurmaPorId("INF-01", admin)); // a turma continua cadastrada
        assertThrows(exception.TurmaNaoEncontradaException.class,
                () -> sistema.pesquisarTurmaPorId("CA-01", admin));
        assertEquals("INF-01", sistema.pesquisarCatequisandoPorId("CQS001", admin).getTurma().getIdTurma());
        assertTrue(sistema.pesquisarCatequisandoPorId("CQS003", admin).isAguardandoTurma());
    }

    @Nested
    @DisplayName("Operações de administrador")
    class SoAdministrador {

        private void todasRecusadasPara(Usuario operador) {
            for (Executable operacao : operacoesDeAdministrador(operador)) {
                assertThrows(AcessoNegadoException.class, operacao);
            }

            assertNadaMudou();
        }

        @Test
        @DisplayName("catequista comum é recusado em todas")
        void catequistaComum() {
            todasRecusadasPara(maria);
        }

        @Test
        @DisplayName("catequisando e responsável são recusados em todas")
        void catequisandoEResponsavel() {
            todasRecusadasPara(ana);
            todasRecusadasPara(paula);
        }

        @Test
        @DisplayName("sem operador é recusado em todas")
        void semOperador() {
            todasRecusadasPara(null);
        }

        @Test
        @DisplayName("uma cópia do administrador (mesmo ID, outro objeto) é recusada")
        void copiaDoAdministrador() {
            Administrador copia = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");

            todasRecusadasPara(copia);
        }

        @Test
        @DisplayName("um administrador que não está cadastrado é recusado")
        void administradorNaoCadastrado() {
            todasRecusadasPara(new Administrador("ADM666", "Intruso", "83911110000", 30, "intruso123"));
        }

        @Test
        @DisplayName("o administrador consegue fazer tudo")
        void administradorConsegue() {
            sistema.cadastrarAdministrador(
                    new Administrador("ADM002", "Outro Admin", "83911110000", 30, "outra1234"), admin);
            sistema.cadastrarCatequista(
                    new Catequista("CAT009", "Nova", "83900000009", 30, "senha123", "2024"), admin);
            sistema.atualizarCatequista("CAT001", "83900001111", 41, "2014", admin);
            sistema.cadastrarTurma(new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa), admin);
            sistema.removerTurma("CA-01", admin);
            sistema.cadastrarTurma(new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa), admin);
            sistema.transferirCatequisando("CQS003", "CA-01", admin);
            sistema.removerCatequista("CAT009", admin); // sem turma, pode sair

            assertEquals("83900001111", sistema.pesquisarCatequistaPorId("CAT001", admin).getTelefone());
            assertEquals("CA-01", sistema.pesquisarCatequisandoPorId("CQS003", admin).getTurma().getIdTurma());
            assertNotNull(sistema.pesquisarUsuarioPorId("ADM002", admin));
            assertThrows(exception.CatequistaNaoEncontradoException.class,
                    () -> sistema.pesquisarCatequistaPorId("CAT009", admin));
        }

        @Test
        @DisplayName("o catequista coordenador conta como administrador")
        void coordenadorConta() {
            sistema.cadastrarCatequista(
                    new Catequista("CAT009", "Nova", "83900000009", 30, "senha123", "2024"), coordenador);
            sistema.cadastrarTurma(new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa), coordenador);
            sistema.transferirCatequisando("CQS003", "CA-01", coordenador);

            assertNotNull(sistema.pesquisarCatequistaPorId("CAT009", admin));
            assertEquals("CA-01", sistema.pesquisarCatequisandoPorId("CQS003", admin).getTurma().getIdTurma());
        }

        @Test
        @DisplayName("a recusa é uma AcessoNegadoException, que também é IllegalArgumentException")
        void tipoDaExcecao() {
            AcessoNegadoException e = assertThrows(AcessoNegadoException.class,
                    () -> sistema.removerTurma("INF-01", maria));

            assertInstanceOf(IllegalArgumentException.class, e);
            assertTrue(e.getMessage().contains("administrador"));
        }
    }

    @Nested
    @DisplayName("Catequisandos: o catequista só mexe na própria turma")
    class CatequisandosDoCatequista {

        @Test
        @DisplayName("na própria turma ele cadastra, altera e remove")
        void naPropriaTurma() {
            sistema.cadastrarCatequisando(novo("CQS010", "novo.dez", infantil, paula), maria);
            assertEquals("INF-01", sistema.pesquisarCatequisandoPorId("CQS010", admin).getTurma().getIdTurma());

            sistema.atualizarCatequisando("CQS010", "83900001234", 11,
                    List.of(new VinculoResponsavel(paula, "Mãe")), maria);
            assertEquals("83900001234", sistema.pesquisarCatequisandoPorId("CQS010", admin).getTelefone());

            sistema.removerCatequisando("CQS010", maria);
            assertThrows(exception.CatequisandoNaoEncontradoException.class,
                    () -> sistema.pesquisarCatequisandoPorId("CQS010", admin));
        }

        @Test
        @DisplayName("qualquer um dos dois catequistas da turma pode")
        void osDoisCatequistas() {
            sistema.atualizarCatequisando("CQS002", "83900002222", 17,
                    List.of(new VinculoResponsavel(jose, "Pai")), joao);
            sistema.atualizarCatequisando("CQS002", "83900003333", 17,
                    List.of(new VinculoResponsavel(jose, "Pai")), lia);

            assertEquals("83900003333", sistema.pesquisarCatequisandoPorId("CQS002", admin).getTelefone());
        }

        @Test
        @DisplayName("em turma de outro catequista é recusado, e nada muda")
        void emOutraTurma() {
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.cadastrarCatequisando(novo("CQS010", "novo.dez", jovem, jose), maria));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.atualizarCatequisando("CQS002", "83900009999", 17,
                            List.of(new VinculoResponsavel(jose, "Pai")), maria));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.removerCatequisando("CQS002", maria));

            assertThrows(exception.CatequisandoNaoEncontradoException.class,
                    () -> sistema.pesquisarCatequisandoPorId("CQS010", admin));
            assertEquals("83966660002", sistema.pesquisarCatequisandoPorId("CQS002", admin).getTelefone());
        }

        @Test
        @DisplayName("catequisando sem turma é só do administrador")
        void semTurma() {
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.cadastrarCatequisando(novo("CQS010", "novo.dez", null, null), maria));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.atualizarCatequisando("CQS003", "83900009999", 12, List.of(), maria));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.removerCatequisando("CQS003", maria));

            assertTrue(sistema.pesquisarCatequisandoPorId("CQS003", admin).isAguardandoTurma());
            assertThrows(exception.CatequisandoNaoEncontradoException.class,
                    () -> sistema.pesquisarCatequisandoPorId("CQS010", admin));
        }

        @Test
        @DisplayName("ele não transfere catequisando de turma, nem para a própria")
        void naoTransfere() {
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.transferirCatequisando("CQS003", "INF-01", maria));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.transferirCatequisando("CQS001", "CJ-01", maria));

            assertEquals("INF-01", sistema.pesquisarCatequisandoPorId("CQS001", admin).getTurma().getIdTurma());
        }

        @Test
        @DisplayName("catequisando e responsável não alteram catequisandos")
        void catequisandoEResponsavelNaoAlteram() {
            for (Usuario op : new Usuario[]{ana, paula, null}) {
                assertThrows(AcessoNegadoException.class,
                        () -> sistema.cadastrarCatequisando(novo("CQS010", "novo.dez", infantil, paula), op));
                assertThrows(AcessoNegadoException.class,
                        () -> sistema.atualizarCatequisando("CQS001", "83900009999", 9,
                                List.of(new VinculoResponsavel(paula, "Mãe")), op));
                assertThrows(AcessoNegadoException.class,
                        () -> sistema.removerCatequisando("CQS001", op));
            }

            assertNotNull(sistema.pesquisarCatequisandoPorId("CQS001", admin));
            assertEquals("83966660001", sistema.pesquisarCatequisandoPorId("CQS001", admin).getTelefone());
        }

        @Test
        @DisplayName("uma cópia do catequista (mesmo ID, outro objeto) é recusada")
        void copiaDoCatequista() {
            Catequista copia = new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015");

            assertThrows(AcessoNegadoException.class,
                    () -> sistema.removerCatequisando("CQS001", copia));
            assertNotNull(sistema.pesquisarCatequisandoPorId("CQS001", admin));
        }

        @Test
        @DisplayName("o administrador e o coordenador mexem em qualquer turma, inclusive sem turma")
        void administradorEmQualquerTurma() {
            sistema.cadastrarCatequisando(novo("CQS010", "novo.dez", jovem, jose), admin);
            sistema.atualizarCatequisando("CQS003", "83900009999", 12, List.of(), coordenador);
            sistema.removerCatequisando("CQS002", coordenador);

            assertNotNull(sistema.pesquisarCatequisandoPorId("CQS010", admin));
            assertEquals("83900009999", sistema.pesquisarCatequisandoPorId("CQS003", admin).getTelefone());
        }

        @Test
        @DisplayName("catequisando que não existe: administrador recebe 'não encontrado'; catequista, recusa")
        void naoExiste() {
            assertThrows(exception.CatequisandoNaoEncontradoException.class,
                    () -> sistema.removerCatequisando("NAO-EXISTE", admin));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.removerCatequisando("NAO-EXISTE", maria));
        }
    }

    @Nested
    @DisplayName("Recusa não grava no banco")
    class Persistencia {

        @TempDir
        Path pasta;

        @Test
        @DisplayName("uma operação recusada não altera o banco")
        void recusadaNaoGrava() {
            Path arquivo = pasta.resolve("permissoes.db");

            try (PersistenciaTest.Programa p = new PersistenciaTest.Programa(arquivo)) {
                Administrador adm = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
                p.sistema.cadastrarAdministradorInicial(adm);

                Catequista c1 = new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015");
                Catequista c2 = new Catequista("CAT002", "João Pereira", "83988880002", 35, "senha123", "2019");
                p.sistema.cadastrarCatequista(c1, adm);
                p.sistema.cadastrarCatequista(c2, adm);
                p.sistema.cadastrarTurma(new Turma("INF-01", TipoTurma.CATEQUESE, c1), adm);
            }

            try (PersistenciaTest.Programa p = new PersistenciaTest.Programa(arquivo)) {
                Usuario maria = p.sistema.pesquisarUsuarioPorLogin("CAT001");

                assertThrows(AcessoNegadoException.class,
                        () -> p.sistema.atualizarCatequista("CAT002", "83900001111", 36, "2018", maria));
                assertThrows(AcessoNegadoException.class,
                        () -> p.sistema.removerTurma("INF-01", maria));
            }

            try (PersistenciaTest.Programa p = new PersistenciaTest.Programa(arquivo)) {
                Usuario adm = p.sistema.pesquisarUsuarioPorLogin("ADM001");

                assertEquals("83988880002", p.sistema.pesquisarCatequistaPorId("CAT002", adm).getTelefone());
                assertEquals(1, p.sistema.pesquisarTurmaPorId("INF-01", adm).size());
            }
        }
    }
}