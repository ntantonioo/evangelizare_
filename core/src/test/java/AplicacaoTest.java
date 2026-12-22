import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import aplicacao.Aplicacao;
import model.*;
import persistencia.PersistenciaException;

// a montagem do sistema (banco, persistencia, registro de acoes e servicos) feita num lugar so
class AplicacaoTest {

    static {
        // deixa o hash de senha rapido nos testes (so afeta esta execucao)
        System.setProperty("evangelizare.hash.iteracoes", "1000");
    }

    @TempDir
    Path pasta;

    private Path banco() {
        return pasta.resolve("aplicacao.db");
    }

    // depois de reiniciar, o administrador e o usuario carregado do banco
    private static Usuario admin(Aplicacao a) {
        return a.sistema().pesquisarUsuarioPorLogin("ADM001");
    }

    @Test
    @DisplayName("abre um banco novo, e os dados gravados voltam depois de fechar e abrir de novo")
    void dadosSobrevivem() {
        try (Aplicacao a = Aplicacao.abrir(banco())) {
            a.sistema().cadastrarAdministradorInicial(
                    new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234"));
        }

        try (Aplicacao a = Aplicacao.abrir(banco())) {
            assertTrue(a.sistema().existeAdministrador());
            assertTrue(a.sistema().autenticarUsuario("ADM001", "admin1234"));
        }
    }

    @Test
    @DisplayName("o registro de ações está ligado e é gravado no banco")
    void registroDeAcoes() {
        try (Aplicacao a = Aplicacao.abrir(banco())) {
            Administrador adm = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
            a.sistema().cadastrarAdministradorInicial(adm);
            a.sistema().cadastrarCatequista(
                    new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015"), adm);

            List<RegistroDeAuditoria> registros =
                    a.auditoria().pesquisarRegistrosDeAuditoria(null, null, null, adm);

            assertEquals(2, registros.size());
            assertEquals(AcaoAuditada.CADASTRAR_CATEQUISTA, registros.get(0).getAcao(), "o mais recente primeiro");
        }

        try (Aplicacao a = Aplicacao.abrir(banco())) {
            assertEquals(2, a.auditoria().pesquisarRegistrosDeAuditoria(null, null, null, admin(a)).size());
        }
    }

    @Test
    @DisplayName("as atividades também passam pelo registro de ações e pela persistência")
    void atividadesRegistradas() {
        try (Aplicacao a = Aplicacao.abrir(banco())) {
            Administrador adm = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
            a.sistema().cadastrarAdministradorInicial(adm);
            Catequista rosa = new Catequista("CAT003", "Rosa Lima", "83988880003", 50, "senha123", "2010");
            a.sistema().cadastrarCatequista(rosa, adm);
            a.sistema().cadastrarTurma(new Turma("T1", "Crisma Adulto", TipoTurma.CRISMA_ADULTO, rosa), adm);

            Usuario operadora = a.sistema().pesquisarUsuarioPorLogin("CAT003");
            a.atividades().cadastrarAtividade("ATV-1", "Ler o Evangelho", "Lucas 1", null, "T1", operadora);

            assertEquals(AcaoAuditada.CADASTRAR_ATIVIDADE,
                    a.auditoria().pesquisarRegistrosDeAuditoria("Evangelho", null, null, adm).get(0).getAcao());
        }

        try (Aplicacao a = Aplicacao.abrir(banco())) {
            assertEquals("Ler o Evangelho", a.atividades().pesquisarAtividadePorId("ATV-1", admin(a)).getTitulo());
        }
    }

    @Test
    @DisplayName("o login registra a entrada e a senha errada, e os dois voltam depois de reiniciar")
    void loginRegistradoEPersistido() {
        try (Aplicacao a = Aplicacao.abrir(banco())) {
            a.sistema().cadastrarAdministradorInicial(
                    new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234"));

            assertEquals(service.autenticacao.ResultadoDoLogin.Situacao.CREDENCIAIS_INVALIDAS,
                    a.autenticacao().entrar("ADM001", "senha-errada").getSituacao());
            assertTrue(a.autenticacao().entrar("ADM001", "admin1234").isEntrou());
        }

        try (Aplicacao a = Aplicacao.abrir(banco())) {
            List<AcaoAuditada> acoes = a.auditoria().pesquisarRegistrosDeAuditoria(null, null, null, admin(a))
                    .stream().map(RegistroDeAuditoria::getAcao).toList();

            assertTrue(acoes.contains(AcaoAuditada.LOGIN_FALHOU), acoes.toString());
            assertTrue(acoes.contains(AcaoAuditada.LOGIN), acoes.toString());
        }
    }

    @Test
    @DisplayName("a sessão do site acha o usuário cadastrado pelo ID")
    void usuarioDaSessao() {
        try (Aplicacao a = Aplicacao.abrir(banco())) {
            a.sistema().cadastrarAdministradorInicial(
                    new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234"));

            assertEquals("Administrador", a.autenticacao().pesquisarUsuarioDaSessao("ADM001").getNome());
            assertNull(a.autenticacao().pesquisarUsuarioDaSessao("NAO-EXISTE"));
        }
    }

    @Test
    @DisplayName("o serviço de responsáveis fica ligado ao sistema montado")
    void responsaveisLigado() {
        try (Aplicacao a = Aplicacao.abrir(banco())) {
            assertNotNull(a.responsaveis());
            assertNotNull(a.atividades());
            assertNotNull(a.auditoria());
        }
    }

    @Test
    @DisplayName("banco de uma versão mais nova que o sistema: não abre, e o arquivo não fica preso")
    void bancoMaisNovoNaoAbre() throws Exception {
        try (Aplicacao a = Aplicacao.abrir(banco())) {
            a.sistema().cadastrarAdministradorInicial(
                    new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234"));
        }

        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + banco());
             Statement s = c.createStatement()) {
            s.execute("PRAGMA user_version = 99");
        }

        assertThrows(PersistenciaException.class, () -> Aplicacao.abrir(banco()));

        // o arquivo continua usável por outra conexão: nada ficou aberto
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + banco());
             Statement s = c.createStatement()) {
            assertDoesNotThrow(() -> s.execute("PRAGMA user_version = 5"));
        }

        assertTrue(Files.exists(banco()), "os dados continuam lá");
    }

    @Test
    @DisplayName("fechar duas vezes não dá erro")
    void fecharDuasVezes() {
        Aplicacao a = Aplicacao.abrir(banco());

        a.close();

        assertDoesNotThrow(a::close);
    }

    @Test
    @DisplayName("o caminho do banco é dados/evangelizare.db, ou o que for configurado")
    void caminhoDoBanco() {
        assertEquals(Path.of("dados", "evangelizare.db"), Aplicacao.caminhoDoBanco(null));
        assertEquals(Path.of("dados", "evangelizare.db"), Aplicacao.caminhoDoBanco(""));
        assertEquals(Path.of("dados", "evangelizare.db"), Aplicacao.caminhoDoBanco("   "));
        assertEquals(Path.of("outro", "meu.db"), Aplicacao.caminhoDoBanco("  outro/meu.db "));
    }
}
