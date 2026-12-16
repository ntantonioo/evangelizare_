import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import model.*;
import service.SistemaEvangelizareMap;

// o nome da turma: texto livre escolhido pelo administrador, obrigatorio e sem repetir
class SistemaEvangelizareMapNomeDaTurmaTest {

    static {
        // deixa o hash de senha rapido nos testes (so afeta esta execucao)
        System.setProperty("evangelizare.hash.iteracoes", "1000");
    }

    private SistemaEvangelizareMap sistema;
    private Administrador admin;
    private Catequista maria, joao, rosa;

    @BeforeEach
    void setUp() {
        sistema = new SistemaEvangelizareMap();

        admin = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        sistema.cadastrarAdministradorInicial(admin);

        maria = new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015");
        joao = new Catequista("CAT002", "João Pereira", "83988880002", 35, "senha123", "2019");
        rosa = new Catequista("CAT003", "Rosa Lima", "83988880003", 50, "senha123", "2010");
        sistema.cadastrarCatequista(maria, admin);
        sistema.cadastrarCatequista(joao, admin);
        sistema.cadastrarCatequista(rosa, admin);
    }

    private Turma turma(String id, String nome, Catequista catequista) {
        return new Turma(id, nome, TipoTurma.CRISMA_JOVEM, catequista);
    }

    @Test
    @DisplayName("cadastra a turma com o nome escolhido, e o ID não precisa parecer com o nome")
    void cadastraComNome() {
        sistema.cadastrarTurma(turma("8f14e45f-ceea-467f-a8d9-0123456789ab", "Crisma Jovem 2026 - sábado", maria), admin);

        Turma salva = sistema.pesquisarTurmaPorId("8f14e45f-ceea-467f-a8d9-0123456789ab", admin).get(0);

        assertEquals("Crisma Jovem 2026 - sábado", salva.getNome());
    }

    @Test
    @DisplayName("o nome é obrigatório")
    void nomeObrigatorio() {
        assertThrows(IllegalArgumentException.class, () -> sistema.cadastrarTurma(turma("T1", null, maria), admin));
        assertThrows(IllegalArgumentException.class, () -> sistema.cadastrarTurma(turma("T1", "   ", maria), admin));

        assertFalse(sistema.existeTurma("T1"));
    }

    @Test
    @DisplayName("o nome tem tamanho máximo")
    void tamanhoMaximo() {
        String grande = "x".repeat(Turma.TAMANHO_MAXIMO_DO_NOME + 1);

        assertThrows(IllegalArgumentException.class, () -> sistema.cadastrarTurma(turma("T1", grande, maria), admin));
        assertDoesNotThrow(() -> sistema.cadastrarTurma(
                turma("T1", "x".repeat(Turma.TAMANHO_MAXIMO_DO_NOME), maria), admin));
    }

    @Test
    @DisplayName("o nome não pode repetir, sem diferenciar maiúsculas nem espaços das pontas")
    void nomeUnico() {
        sistema.cadastrarTurma(turma("T1", "Crisma Jovem 2026", maria), admin);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> sistema.cadastrarTurma(turma("T2", "  CRISMA JOVEM 2026 ", joao), admin));

        assertTrue(e.getMessage().contains("nome"));
        assertFalse(sistema.existeTurma("T2"));
    }

    @Test
    @DisplayName("ID repetido continua dando a mensagem do ID")
    void idRepetido() {
        sistema.cadastrarTurma(turma("T1", "Crisma Jovem 2026", maria), admin);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> sistema.cadastrarTurma(turma("T1", "Outro nome", joao), admin));

        assertTrue(e.getMessage().contains("ID"));
    }

    @Test
    @DisplayName("turmas de etapas diferentes também não podem ter o mesmo nome")
    void nomeUnicoEntreEtapas() {
        sistema.cadastrarTurma(turma("T1", "Turma de sábado", maria), admin);

        assertThrows(IllegalArgumentException.class, () -> sistema.cadastrarTurma(
                new Turma("T2", "Turma de sábado", TipoTurma.CATEQUESE, joao), admin));
    }

    @Test
    @DisplayName("editar renomeia a turma, sem mexer no ID")
    void editarRenomeia() {
        sistema.cadastrarTurma(turma("T1", "Crisma Jovem 2026", maria), admin);

        sistema.editarTurma(turma("T1", "Crisma Jovem 2026 - noite", maria), admin);

        Turma editada = sistema.pesquisarTurmaPorId("T1", admin).get(0);
        assertEquals("T1", editada.getIdTurma());
        assertEquals("Crisma Jovem 2026 - noite", editada.getNome());
    }

    @Test
    @DisplayName("editar mantendo o mesmo nome (ou só mudando maiúsculas) é permitido")
    void editarComOProprioNome() {
        sistema.cadastrarTurma(turma("T1", "Crisma Jovem 2026", maria), admin);

        assertDoesNotThrow(() -> sistema.editarTurma(turma("T1", "Crisma Jovem 2026", maria), admin));
        assertDoesNotThrow(() -> sistema.editarTurma(turma("T1", "CRISMA JOVEM 2026", maria), admin));

        assertEquals("CRISMA JOVEM 2026", sistema.pesquisarTurmaPorId("T1", admin).get(0).getNome());
    }

    @Test
    @DisplayName("editar com o nome de outra turma é recusado, e a turma continua como estava")
    void editarComNomeDeOutra() {
        sistema.cadastrarTurma(turma("T1", "Crisma Jovem 2026", maria), admin);
        sistema.cadastrarTurma(turma("T2", "Crisma Adulto 2026", joao), admin);

        assertThrows(IllegalArgumentException.class,
                () -> sistema.editarTurma(turma("T2", "crisma jovem 2026", joao), admin));

        assertEquals("Crisma Adulto 2026", sistema.pesquisarTurmaPorId("T2", admin).get(0).getNome());
    }

    @Test
    @DisplayName("editar com nome vazio é recusado, e nada é alterado (nem os catequistas)")
    void editarComNomeInvalido() {
        sistema.cadastrarTurma(turma("T1", "Crisma Jovem 2026", maria), admin);

        assertThrows(IllegalArgumentException.class,
                () -> sistema.editarTurma(turma("T1", " ", joao), admin));

        Turma intacta = sistema.pesquisarTurmaPorId("T1", admin).get(0);
        assertEquals("Crisma Jovem 2026", intacta.getNome());
        assertEquals(List.of(maria), intacta.getCatequistas(), "o catequista não pode ter mudado");
    }

    @Test
    @DisplayName("o construtor antigo (sem nome) continua valendo: o nome é o ID")
    void construtorAntigo() {
        sistema.cadastrarTurma(new Turma("INF-01", TipoTurma.CATEQUESE, maria), admin);
        sistema.cadastrarTurma(new Turma("CJ-01", TipoTurma.CRISMA_JOVEM, joao), admin);

        assertEquals("INF-01", sistema.pesquisarTurmaPorId("INF-01", admin).get(0).getNome());
        assertEquals("CJ-01", sistema.pesquisarTurmaPorId("CJ-01", admin).get(0).getNome());
    }

    @Test
    @DisplayName("quem não é administrador não cadastra nem renomeia turma")
    void soAdministrador() {
        assertThrows(exception.AcessoNegadoException.class,
                () -> sistema.cadastrarTurma(turma("T1", "Crisma Jovem 2026", maria), maria));

        sistema.cadastrarTurma(turma("T1", "Crisma Jovem 2026", maria), admin);

        assertThrows(exception.AcessoNegadoException.class,
                () -> sistema.editarTurma(turma("T1", "Outro nome", maria), maria));
        assertEquals("Crisma Jovem 2026", sistema.pesquisarTurmaPorId("T1", admin).get(0).getNome());
    }

    @Test
    @DisplayName("as listas de turmas por etapa trazem o nome")
    void listasTrazemONome() {
        sistema.cadastrarTurma(turma("T1", "Crisma Jovem 2026", maria), admin);

        assertEquals("Crisma Jovem 2026", sistema.pesquisarTurmaPorTipo("CRISMA_JOVEM", admin).get(0).getNome());
        assertEquals("Crisma Jovem 2026", sistema.pesquisarTurmaPorCatequista("CAT001", admin).get(0).getNome());
    }
}