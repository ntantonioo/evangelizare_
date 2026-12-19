import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import model.*;

/**
 * Quem aguarda turma é gravado com o campo da turma vazio e volta do banco
 * do mesmo jeito. Cada teste usa um arquivo de banco numa pasta temporária.
 */
class PersistenciaAguardandoTurmaTest {

    // O serviço exige que o operador seja o usuário cadastrado (a instância carregada do banco).
    private static Usuario admin(PersistenciaTest.Programa p) {
        return p.sistema.pesquisarUsuarioPorLogin("ADM001");
    }

    static {
        // Deixa o hash de senha rápido nos testes (só afeta esta execução).
        System.setProperty("evangelizare.hash.iteracoes", "1000");
    }

    @TempDir
    Path pasta;

    private Path arquivo() {
        return pasta.resolve("teste.db");
    }

    private PersistenciaTest.Programa abrir() {
        return new PersistenciaTest.Programa(arquivo());
    }

    // Administrador, uma catequista e as turmas INF-01 (Infantil) e CA-01 (Adulto).
    private static Administrador cenario(PersistenciaTest.Programa p) {
        Administrador admin = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        p.sistema.cadastrarAdministradorInicial(admin);

        Catequista maria = new Catequista("CAT001", "Maria Souza", "83988880000", 40, "senha123", "2015");
        Catequista rosa = new Catequista("CAT003", "Rosa Lima", "83988880002", 50, "senha123", "2010");
        p.sistema.cadastrarCatequista(maria, admin);
        p.sistema.cadastrarCatequista(rosa, admin);

        p.sistema.cadastrarTurma(new Turma("INF-01", TipoTurma.CATEQUESE, maria), admin);
        p.sistema.cadastrarTurma(new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa), admin);

        return admin;
    }

    private static Catequisando familiaDeAna() {
        Catequisando ana = new Catequisando("CQS001", "Ana Clara", "83966660000", 9, "ZZZZ-0000", null);
        ana.setLogin("ana.clara");

        Responsavel paula = new Responsavel("RESP-PAULA", "Paula Lima", "83977770000", 40, "K7M2-9QXA");
        paula.setLogin("paula.lima");
        ana.adicionarResponsavel(paula, "Mãe");

        return ana;
    }

    @Test
    @DisplayName("o campo da turma fica vazio no banco")
    void campoDaTurmaVazio() throws SQLException {
        try (PersistenciaTest.Programa p = abrir()) {
            cenario(p);
            p.sistema.cadastrarCatequisando(familiaDeAna(), admin(p));
        }

        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo());
             Statement st = c.createStatement();
             ResultSet r = st.executeQuery("SELECT id_turma FROM usuario WHERE id = 'CQS001'")) {

            assertTrue(r.next());
            assertNull(r.getString(1));
            assertTrue(r.wasNull());
        }
    }

    @Test
    @DisplayName("continua aguardando turma, com a família, depois de reiniciar o sistema")
    void sobreviveAReiniciar() {
        try (PersistenciaTest.Programa p = abrir()) {
            cenario(p);
            p.sistema.cadastrarCatequisando(familiaDeAna(), admin(p));
        }

        try (PersistenciaTest.Programa p = abrir()) {
            List<Catequisando> aguardando = p.sistema.pesquisarCatequisandosAguardandoTurma(admin(p));

            assertEquals(List.of("CQS001"),
                    aguardando.stream().map(Catequisando::getId).collect(Collectors.toList()));

            Catequisando ana = aguardando.get(0);
            assertNull(ana.getTurma());
            assertEquals("Mãe", ana.getParentescoDe("RESP-PAULA"));

            assertTrue(p.sistema.autenticarUsuario("paula.lima", "K7M2-9QXA"));
            assertFalse(p.sistema.autenticarUsuario("ana.clara", "ZZZZ-0000"));
        }
    }

    @Test
    @DisplayName("a turma definida depois é gravada, e a pessoa deixa a lista de espera")
    void turmaDefinidaPersiste() {
        try (PersistenciaTest.Programa p = abrir()) {
            Administrador admin = cenario(p);
            p.sistema.cadastrarCatequisando(
                    new Catequisando("CQS002", "Dani Alves", "83966660002", 30, "ZZZZ-0000", null), admin);

            p.sistema.transferirCatequisando("CQS002", "CA-01", admin);
            p.sistema.redefinirSenha("CQS002", "NOVO-1234", admin);
        }

        try (PersistenciaTest.Programa p = abrir()) {
            assertTrue(p.sistema.pesquisarCatequisandosAguardandoTurma(admin(p)).isEmpty());
            assertEquals("CA-01", p.sistema.pesquisarCatequisandoPorId("CQS002", admin(p)).getTurma().getIdTurma());
        }
    }

    @Test
    @DisplayName("quem aguarda turma pode ser removido, e a remoção é gravada")
    void remocaoPersiste() {
        try (PersistenciaTest.Programa p = abrir()) {
            cenario(p);
            p.sistema.cadastrarCatequisando(familiaDeAna(), admin(p));
            p.sistema.removerCatequisando("CQS001", admin(p));
        }

        try (PersistenciaTest.Programa p = abrir()) {
            assertTrue(p.sistema.pesquisarCatequisandosAguardandoTurma(admin(p)).isEmpty());
            assertNull(p.sistema.pesquisarUsuarioPorId("CQS001", admin(p)));
        }
    }

    @Test
    @DisplayName("consultar quem aguarda turma não grava nada")
    void consultaNaoGrava() {
        try (PersistenciaTest.Programa p = abrir()) {
            cenario(p);
            p.sistema.cadastrarCatequisando(familiaDeAna(), admin(p));

            // registrar a criança e a mãe grava duas linhas de usuário e uma de vínculo
            assertEquals(3, p.repositorio.linhasAlteradasNaUltimaSincronizacao());

            p.sistema.pesquisarCatequisandosAguardandoTurma(admin(p));

            assertEquals(3, p.repositorio.linhasAlteradasNaUltimaSincronizacao(),
                    "continua sendo a gravação anterior");
        }
    }
}