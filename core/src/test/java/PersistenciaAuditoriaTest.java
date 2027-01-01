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

import exception.AcessoNegadoException;
import model.*;

/**
 * O registro de ações no banco de dados: gravado na mesma transação da operação, e
 * recuperado igual depois de reiniciar o sistema. Cada teste usa um arquivo temporário.
 */
class PersistenciaAuditoriaTest {

    static {
        // Deixa o hash de senha rápido nos testes (só afeta esta execução).
        System.setProperty("evangelizare.hash.iteracoes", "1000");
    }

    @TempDir
    Path pasta;

    private Path arquivo() {
        return pasta.resolve("auditoria.db");
    }

    // Monta as peças como o Main, com o registro de ações ligado.
    private PersistenciaTest.Programa abrir() {
        return new PersistenciaTest.Programa(arquivo(), true);
    }

    // Depois de reiniciar, o administrador é o usuário carregado do banco.
    private static Usuario admin(PersistenciaTest.Programa p) {
        return p.sistema.pesquisarUsuarioPorLogin("ADM001");
    }

    // O administrador, a catequista Rosa e a turma CA-01 (Crisma Adulto).
    private static Administrador cenario(PersistenciaTest.Programa p) {
        Administrador adm = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        p.sistema.cadastrarAdministradorInicial(adm);

        Catequista rosa = new Catequista("CAT003", "Rosa Lima", "83988880003", 50, "senha123", "2010");
        p.sistema.cadastrarCatequista(rosa, adm);
        p.sistema.cadastrarTurma(new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa), adm);

        return adm;
    }

    private static List<String> resumo(List<RegistroDeAuditoria> lista) {
        return lista.stream()
                .map(r -> r.getOrdem() + ":" + r.getAcao() + ":" + r.getResultado())
                .collect(Collectors.toList());
    }

    @Test
    @DisplayName("os registros voltam iguais depois de reiniciar o sistema")
    void sobreviveAReiniciar() {
        List<RegistroDeAuditoria> antes;

        try (PersistenciaTest.Programa p = abrir()) {
            Administrador adm = cenario(p);
            p.sistema.cadastrarCatequisando(
                    new Catequisando("CQS001", "Dani Alves", "83966660002", 30, "ZZZZ-0000",
                            p.sistema.pesquisarTurmaPorId("CA-01", adm).get(0)), adm);

            antes = p.auditoria.listarRegistros();
        }

        assertEquals(List.of(
                "1:CADASTRAR_ADMINISTRADOR_INICIAL:SUCESSO",
                "2:CADASTRAR_CATEQUISTA:SUCESSO",
                "3:CADASTRAR_TURMA:SUCESSO",
                "4:CADASTRAR_CATEQUISANDO:SUCESSO"), resumo(antes).subList(0, 4));

        try (PersistenciaTest.Programa p = abrir()) {
            assertEquals(antes.stream().limit(4).collect(Collectors.toList()),
                    p.auditoria.listarRegistros().stream().limit(4).collect(Collectors.toList()),
                    "nome, perfil, ação, alvo, hora e resultado voltam iguais");
        }
    }

    @Test
    @DisplayName("a linha do registro vai ao banco na mesma gravação da operação")
    void mesmaTransacao() {
        try (PersistenciaTest.Programa p = abrir()) {
            Administrador adm = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
            p.sistema.cadastrarAdministradorInicial(adm);

            // um usuário novo e uma linha de registro, e nada além disso
            assertEquals(2, p.repositorio.linhasAlteradasNaUltimaSincronizacao());

            p.sistema.cadastrarCatequista(
                    new Catequista("CAT003", "Rosa Lima", "83988880003", 50, "senha123", "2010"), adm);

            assertEquals(2, p.repositorio.linhasAlteradasNaUltimaSincronizacao());
        }
    }

    @Test
    @DisplayName("a tentativa negada fica registrada no banco, e a operação não acontece")
    void negadaPersiste() {
        try (PersistenciaTest.Programa p = abrir()) {
            cenario(p);
            Usuario rosa = p.sistema.pesquisarUsuarioPorLogin("CAT003");

            assertThrows(AcessoNegadoException.class, () -> p.sistema.removerTurma("CA-01", rosa));

            assertEquals(1, p.repositorio.linhasAlteradasNaUltimaSincronizacao(),
                    "só a linha do registro foi para o banco");
        }

        try (PersistenciaTest.Programa p = abrir()) {
            List<RegistroDeAuditoria> lista = p.auditoria.listarRegistros();
            RegistroDeAuditoria ultimo = lista.get(lista.size() - 1);

            assertEquals(ResultadoAuditoria.NEGADO, ultimo.getResultado());
            assertEquals(AcaoAuditada.REMOVER_TURMA, ultimo.getAcao());
            assertEquals("Rosa Lima", ultimo.getNomeOperador());
            assertEquals("CATEQUISTA", ultimo.getPerfilOperador());
            assertDoesNotThrow(() -> p.sistema.pesquisarTurmaPorId("CA-01", admin(p)), "a turma continua lá");
        }
    }

    @Test
    @DisplayName("quem foi removido continua com nome no registro, depois de reiniciar")
    void nomeDeQuemSaiu() throws SQLException {
        try (PersistenciaTest.Programa p = abrir()) {
            Administrador adm = cenario(p);
            p.sistema.cadastrarCatequisando(
                    new Catequisando("CQS001", "Dani Alves", "83966660002", 30, "ZZZZ-0000",
                            p.sistema.pesquisarTurmaPorId("CA-01", adm).get(0)), adm);
            p.sistema.removerCatequisando("CQS001", adm);
        }

        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo());
             Statement s = c.createStatement()) {

            try (ResultSet r = s.executeQuery("SELECT COUNT(*) FROM usuario WHERE id = 'CQS001'")) {
                r.next();
                assertEquals(0, r.getInt(1), "a pessoa foi removida do sistema");
            }

            try (ResultSet r = s.executeQuery(
                    "SELECT nome_alvo, resultado FROM auditoria WHERE acao = 'REMOVER_CATEQUISANDO'")) {
                assertTrue(r.next());
                assertEquals("Dani Alves", r.getString(1));
                assertEquals("SUCESSO", r.getString(2));
            }
        }
    }

    @Test
    @DisplayName("depois de reiniciar, a numeração continua de onde parou")
    void numeracaoContinua() {
        int ultimaOrdem;

        try (PersistenciaTest.Programa p = abrir()) {
            cenario(p);
            ultimaOrdem = p.auditoria.listarRegistros().size();
        }

        try (PersistenciaTest.Programa p = abrir()) {
            p.sistema.cadastrarCatequista(
                    new Catequista("CAT004", "Lia Matos", "83988880004", 29, "senha123", "2021"), admin(p));

            List<RegistroDeAuditoria> lista = p.auditoria.listarRegistros();
            assertEquals(ultimaOrdem + 1, lista.get(lista.size() - 1).getOrdem());
        }

        try (PersistenciaTest.Programa p = abrir()) {
            assertEquals(ultimaOrdem + 1, p.auditoria.listarRegistros().size());
        }
    }

    @Test
    @DisplayName("consultar não grava nada e não cria registro")
    void consultaNaoGrava() {
        try (PersistenciaTest.Programa p = abrir()) {
            Administrador adm = cenario(p);
            int registros = p.auditoria.listarRegistros().size();
            int gravadas = p.repositorio.linhasAlteradasNaUltimaSincronizacao();

            p.sistema.pesquisarTurmaPorId("CA-01", adm);
            p.sistema.pesquisarCatequistaPorNome("", adm);

            assertEquals(registros, p.auditoria.listarRegistros().size());
            assertEquals(gravadas, p.repositorio.linhasAlteradasNaUltimaSincronizacao());
        }
    }

    @Test
    @DisplayName("abrir o sistema sem o registro ligado não apaga os registros do banco")
    void semOProxyNaoApaga() {
        int registros;

        try (PersistenciaTest.Programa p = abrir()) {
            cenario(p);
            registros = p.auditoria.listarRegistros().size();
        }

        // aqui o registro está carregado e guardado, mas as operações não geram linhas novas
        try (PersistenciaTest.Programa p = new PersistenciaTest.Programa(arquivo(), false)) {
            p.sistema.cadastrarCatequista(
                    new Catequista("CAT004", "Lia Matos", "83988880004", 29, "senha123", "2021"), admin(p));
        }

        try (PersistenciaTest.Programa p = abrir()) {
            assertEquals(registros, p.auditoria.listarRegistros().size(), "nenhuma linha foi perdida");
            assertNotNull(p.sistema.pesquisarCatequistaPorId("CAT004", admin(p)));
        }
    }

    @Test
    @DisplayName("o administrador consulta, depois de reiniciar, do mais recente ao mais antigo")
    void consultaDepoisDeReiniciar() {
        try (PersistenciaTest.Programa p = abrir()) {
            cenario(p);
        }

        try (PersistenciaTest.Programa p = abrir()) {
            List<Integer> porNome = p.auditoria.pesquisarRegistrosDeAuditoria("rosa", null, null, admin(p))
                    .stream().map(RegistroDeAuditoria::getOrdem).collect(Collectors.toList());
            List<Integer> porId = p.auditoria.pesquisarRegistrosDeAuditoria("CA-01", null, null, admin(p))
                    .stream().map(RegistroDeAuditoria::getOrdem).collect(Collectors.toList());
            List<Integer> tudo = p.auditoria.pesquisarRegistrosDeAuditoria(null, null, null, admin(p))
                    .stream().map(RegistroDeAuditoria::getOrdem).collect(Collectors.toList());

            assertEquals(List.of(2), porNome, "o cadastro da Rosa");
            assertEquals(List.of(3), porId, "o cadastro da turma CA-01");
            assertEquals(List.of(3, 2, 1), tudo, "do mais recente para o mais antigo");
        }
    }

    @Test
    @DisplayName("a tabela só aceita SUCESSO ou NEGADO como resultado")
    void restricaoNoBanco() throws SQLException {
        try (PersistenciaTest.Programa p = abrir()) {
            cenario(p);
        }

        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo());
             Statement s = c.createStatement()) {

            assertThrows(SQLException.class, () -> s.execute(
                    "INSERT INTO auditoria (ordem, quando, perfil_operador, acao, tipo_alvo, resultado) "
                            + "VALUES (99, '2026-11-02T10:00', 'ADMINISTRADOR', 'REMOVER_TURMA', 'TURMA', 'TALVEZ')"));
        }
    }

    @Test
    @DisplayName("um banco da versão 3 é atualizado sozinho, sem perder dados, e passa a registrar")
    void migracaoDaVersaoTres() throws SQLException {
        try (PersistenciaTest.Programa p = abrir()) {
            cenario(p);
        }

        // Volta o banco para o estado da versão 3: sem a tabela do registro.
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo());
             Statement s = c.createStatement()) {
            s.execute("DROP TABLE auditoria");
            s.execute("ALTER TABLE turma DROP COLUMN nome"); // a versão 4 ainda não tinha o nome da turma
            s.execute("ALTER TABLE usuario DROP COLUMN data_nascimento");
            s.execute("PRAGMA user_version = 3");
        }

        try (PersistenciaTest.Programa p = abrir()) {
            assertTrue(p.auditoria.listarRegistros().isEmpty(), "o que veio da versão 3 não tem histórico");
            assertTrue(p.sistema.autenticarUsuario("ADM001", "admin1234"), "os dados antigos continuam intactos");
            assertEquals("Rosa Lima", p.sistema.pesquisarCatequistaPorId("CAT003", admin(p)).getNome());

            p.sistema.cadastrarCatequista(
                    new Catequista("CAT004", "Lia Matos", "83988880004", 29, "senha123", "2021"), admin(p));

            assertEquals(1, p.auditoria.listarRegistros().size());
            assertEquals(1, p.auditoria.listarRegistros().get(0).getOrdem());
        }

        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo());
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery("PRAGMA user_version")) {
            r.next();
            assertEquals(6, r.getInt(1), "passou da 3 para a versão atual (a 6)");
        }

        try (PersistenciaTest.Programa p = abrir()) { // abrir de novo não migra outra vez
            assertEquals(1, p.auditoria.listarRegistros().size());
        }
    }
}