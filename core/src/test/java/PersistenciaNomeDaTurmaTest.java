import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import model.*;

// o nome da turma no banco de dados (cada teste usa um arquivo temporario)
class PersistenciaNomeDaTurmaTest {

    static {
        // deixa o hash de senha rapido nos testes (so afeta esta execucao)
        System.setProperty("evangelizare.hash.iteracoes", "1000");
    }

    @TempDir
    Path pasta;

    private Path arquivo() {
        return pasta.resolve("nome-da-turma.db");
    }

    private PersistenciaTest.Programa abrir() {
        return new PersistenciaTest.Programa(arquivo());
    }

    // depois de reiniciar, o administrador e o usuario carregado do banco
    private static Usuario admin(PersistenciaTest.Programa p) {
        return p.sistema.pesquisarUsuarioPorLogin("ADM001");
    }

    private static Administrador cadastrarBase(PersistenciaTest.Programa p) {
        Administrador adm = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        p.sistema.cadastrarAdministradorInicial(adm);

        p.sistema.cadastrarCatequista(
                new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015"), adm);
        p.sistema.cadastrarCatequista(
                new Catequista("CAT002", "João Pereira", "83988880002", 35, "senha123", "2019"), adm);

        return adm;
    }

    @Test
    @DisplayName("o nome da turma volta igual depois de reiniciar, e o ID não muda")
    void nomeSobreviveAReiniciar() {
        try (PersistenciaTest.Programa p = abrir()) {
            Administrador adm = cadastrarBase(p);
            Catequista maria = (Catequista) p.sistema.pesquisarUsuarioPorLogin("CAT001");

            p.sistema.cadastrarTurma(
                    new Turma("8f14e45f-ceea-467f-a8d9-0123456789ab", "Crisma Jovem 2026 - sábado",
                            TipoTurma.CRISMA_JOVEM, maria), adm);
        }

        try (PersistenciaTest.Programa p = abrir()) {
            Turma turma = p.sistema.pesquisarTurmaPorTipo("CRISMA_JOVEM", admin(p)).get(0);

            assertEquals("8f14e45f-ceea-467f-a8d9-0123456789ab", turma.getIdTurma());
            assertEquals("Crisma Jovem 2026 - sábado", turma.getNome());
        }
    }

    @Test
    @DisplayName("renomear a turma é gravado")
    void renomearPersiste() {
        try (PersistenciaTest.Programa p = abrir()) {
            Administrador adm = cadastrarBase(p);
            Catequista maria = (Catequista) p.sistema.pesquisarUsuarioPorLogin("CAT001");

            p.sistema.cadastrarTurma(new Turma("T1", "Turma A", TipoTurma.CRISMA_JOVEM, maria), adm);
            p.sistema.editarTurma(new Turma("T1", "Turma B", TipoTurma.CRISMA_JOVEM, maria), adm);

            assertEquals(1, p.repositorio.linhasAlteradasNaUltimaSincronizacao(), "só a linha da turma mudou");
        }

        try (PersistenciaTest.Programa p = abrir()) {
            assertEquals("Turma B", p.sistema.pesquisarTurmaPorId("T1", admin(p)).get(0).getNome());
        }
    }

    @Test
    @DisplayName("a unicidade do nome continua valendo depois de reiniciar")
    void unicidadeDepoisDeReiniciar() {
        try (PersistenciaTest.Programa p = abrir()) {
            Administrador adm = cadastrarBase(p);
            Catequista maria = (Catequista) p.sistema.pesquisarUsuarioPorLogin("CAT001");

            p.sistema.cadastrarTurma(new Turma("T1", "Turma A", TipoTurma.CRISMA_JOVEM, maria), adm);
        }

        try (PersistenciaTest.Programa p = abrir()) {
            Catequista joao = (Catequista) p.sistema.pesquisarUsuarioPorLogin("CAT002");

            assertThrows(IllegalArgumentException.class, () -> p.sistema.cadastrarTurma(
                    new Turma("T2", "turma a", TipoTurma.CATEQUESE, joao), admin(p)));
        }
    }

    @Test
    @DisplayName("um banco da versão 4 é atualizado sozinho: o nome das turmas antigas é o ID que elas tinham")
    void migracaoDaVersaoQuatro() throws SQLException {
        try (PersistenciaTest.Programa p = abrir()) {
            Administrador adm = cadastrarBase(p);
            Catequista maria = (Catequista) p.sistema.pesquisarUsuarioPorLogin("CAT001");
            Catequista joao = (Catequista) p.sistema.pesquisarUsuarioPorLogin("CAT002");

            p.sistema.cadastrarTurma(new Turma("INF-01", TipoTurma.CATEQUESE, maria), adm);
            p.sistema.cadastrarTurma(new Turma("CJ-01", TipoTurma.CRISMA_JOVEM, joao), adm);
        }

        // volta o banco para o estado da versão 4: a turma ainda não tinha nome
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo());
             Statement s = c.createStatement()) {
            s.execute("ALTER TABLE turma DROP COLUMN nome");
            s.execute("ALTER TABLE usuario DROP COLUMN data_nascimento");
            s.execute("PRAGMA user_version = 4");
        }

        try (PersistenciaTest.Programa p = abrir()) {
            assertEquals("INF-01", p.sistema.pesquisarTurmaPorId("INF-01", admin(p)).get(0).getNome());
            assertEquals("CJ-01", p.sistema.pesquisarTurmaPorId("CJ-01", admin(p)).get(0).getNome());
            assertEquals("Maria Souza", p.sistema.pesquisarTurmaPorId("INF-01", admin(p)).get(0)
                    .getCatequista().getNome(), "os catequistas da turma continuam ligados");

            // e agora dá para dar um nome de verdade
            Catequista maria = (Catequista) p.sistema.pesquisarUsuarioPorLogin("CAT001");
            p.sistema.editarTurma(new Turma("INF-01", "Catequese Infantil - domingo", TipoTurma.CATEQUESE, maria), admin(p));
        }

        try (PersistenciaTest.Programa p = abrir()) {
            assertEquals("Catequese Infantil - domingo", p.sistema.pesquisarTurmaPorId("INF-01", admin(p)).get(0).getNome());
        }

        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo());
             Statement s = c.createStatement();
             ResultSet r = s.executeQuery("PRAGMA user_version")) {
            r.next();
            assertEquals(6, r.getInt(1));
        }
    }

    @Test
    @DisplayName("no banco novo, a coluna do nome é obrigatória")
    void colunaObrigatoria() throws SQLException {
        try (PersistenciaTest.Programa p = abrir()) {
            cadastrarBase(p);
        }

        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo());
             Statement s = c.createStatement()) {

            assertThrows(SQLException.class,
                    () -> s.execute("INSERT INTO turma (id, tipo) VALUES ('X', 'CATEQUESE')"));
        }
    }
}