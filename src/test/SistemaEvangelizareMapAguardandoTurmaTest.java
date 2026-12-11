import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import exception.TurmaNaoEncontradaException;
import model.*;
import service.SistemaEvangelizareMap;
import service.atividade.AtividadeServiceMap;

/**
 * "Aguardando turma": a família é registrada antes de a turma ser definida.
 * As regras que dependem do tipo da turma só são conferidas quando a turma é definida.
 */
class SistemaEvangelizareMapAguardandoTurmaTest {

    static {
        // Deixa o hash de senha rápido nos testes (só afeta esta execução).
        System.setProperty("evangelizare.hash.iteracoes", "1000");
    }

    private static final Clock RELOGIO =
            Clock.fixed(Instant.parse("2026-11-04T12:00:00Z"), ZoneOffset.UTC);

    private SistemaEvangelizareMap sistema;
    private AtividadeServiceMap atividades;
    private Administrador admin;
    private Catequista maria;
    private Turma infantil, jovem, adulto;

    @BeforeEach
    void setUp() {
        sistema = new SistemaEvangelizareMap(RELOGIO);
        atividades = new AtividadeServiceMap(sistema, RELOGIO);

        admin = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        sistema.cadastrarAdministradorInicial(admin);

        maria = new Catequista("CAT001", "Maria Souza", "83988880000", 40, "senha123", "2015");
        Catequista joao = new Catequista("CAT002", "João Pereira", "83988880001", 35, "senha123", "2019");
        Catequista rosa = new Catequista("CAT003", "Rosa Lima", "83988880002", 50, "senha123", "2010");
        sistema.cadastrarCatequista(maria, admin);
        sistema.cadastrarCatequista(joao, admin);
        sistema.cadastrarCatequista(rosa, admin);

        infantil = new Turma("INF-01", TipoTurma.CATEQUESE, maria);
        jovem = new Turma("CJ-01", TipoTurma.CRISMA_JOVEM, joao);
        adulto = new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa);
        sistema.cadastrarTurma(infantil, admin);
        sistema.cadastrarTurma(jovem, admin);
        sistema.cadastrarTurma(adulto, admin);
    }

    private static Responsavel paula() {
        Responsavel r = new Responsavel("RESP-PAULA", "Paula Lima", "83977770000", 40, "K7M2-9QXA");
        r.setLogin("paula.lima");
        return r;
    }

    private static Catequisando semTurma(String id, String nome, String login) {
        Catequisando c = new Catequisando(id, nome, "83966660000", 12, "ZZZZ-0000", null);
        c.setLogin(login);
        return c;
    }

    private static List<String> ids(List<Catequisando> lista) {
        return lista.stream().map(Catequisando::getId).collect(Collectors.toList());
    }

    @Nested
    @DisplayName("Cadastro sem turma")
    class Cadastro {

        @Test
        @DisplayName("registra o catequisando sem turma e sem responsável")
        void registraSemTurmaESemResponsavel() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Ana Clara", "ana.clara"), admin);

            Catequisando salvo = sistema.pesquisarCatequisandoPorId("CQS001", admin);

            assertTrue(salvo.isAguardandoTurma());
            assertTrue(salvo.getResponsaveis().isEmpty());
            assertEquals(List.of("CQS001"), ids(sistema.pesquisarCatequisandosAguardandoTurma(admin)));
        }

        @Test
        @DisplayName("registra a família inteira: o responsável novo também é cadastrado")
        void registraAFamilia() {
            Catequisando ana = semTurma("CQS001", "Ana Clara", "ana.clara");
            ana.adicionarResponsavel(paula(), "Mãe");

            sistema.cadastrarCatequisando(ana, admin);

            assertEquals("Paula Lima", sistema.pesquisarResponsavelPorId("RESP-PAULA", admin).getNome());
            assertEquals(List.of("CQS001"),
                    ids(sistema.pesquisarCatequisandosPorResponsavel("RESP-PAULA", admin)));
        }

        @Test
        @DisplayName("o responsável já recebe o código e consegue entrar, mesmo com o filho sem turma")
        void responsavelJaEntra() {
            Catequisando ana = semTurma("CQS001", "Ana Clara", "ana.clara");
            ana.adicionarResponsavel(paula(), "Mãe");
            sistema.cadastrarCatequisando(ana, admin);

            assertTrue(sistema.autenticarUsuario("paula.lima", "K7M2-9QXA"));
        }

        @Test
        @DisplayName("responsável menor de 18 anos continua sendo recusado, e nada é gravado")
        void responsavelMenorDeIdade() {
            Catequisando ana = semTurma("CQS001", "Ana Clara", "ana.clara");
            ana.adicionarResponsavel(
                    new Responsavel("RESP-JU", "Ju", "83955550000", 16, "K7M2-9QXA"), "Irmã");

            assertThrows(IllegalArgumentException.class, () -> sistema.cadastrarCatequisando(ana, admin));

            assertTrue(sistema.pesquisarCatequisandosAguardandoTurma(admin).isEmpty());
            assertNull(sistema.pesquisarUsuarioPorId("CQS001", admin));
        }

        @Test
        @DisplayName("uma turma informada, mas que não existe, continua sendo recusada")
        void turmaInexistente() {
            Turma fantasma = new Turma("XX-99", TipoTurma.CRISMA_ADULTO, maria);
            Catequisando c = new Catequisando("CQS001", "Ana", "83966660000", 30, "ZZZZ-0000", fantasma);

            assertThrows(TurmaNaoEncontradaException.class, () -> sistema.cadastrarCatequisando(c, admin));
            assertTrue(sistema.pesquisarCatequisandosAguardandoTurma(admin).isEmpty());
        }

        @Test
        @DisplayName("cadastro com turma continua exigindo responsável nas turmas Infantil e Jovem")
        void cadastroComTurmaNaoMudou() {
            Catequisando c = new Catequisando("CQS001", "Ana", "83966660000", 9, "ZZZZ-0000", infantil);

            assertThrows(IllegalArgumentException.class, () -> sistema.cadastrarCatequisando(c, admin));
        }

        @Test
        @DisplayName("a lista de quem aguarda vem em ordem de nome e não inclui quem tem turma")
        void listaOrdenada() {
            sistema.cadastrarCatequisando(semTurma("CQS002", "Zeca", "zeca"), admin);
            sistema.cadastrarCatequisando(semTurma("CQS001", "Ana", "ana"), admin);
            sistema.cadastrarCatequisando(
                    new Catequisando("CQS003", "Beto", "83966660003", 30, "ZZZZ-0000", adulto), admin);

            assertEquals(List.of("CQS001", "CQS002"), ids(sistema.pesquisarCatequisandosAguardandoTurma(admin)));
            assertEquals(List.of("CQS003"), ids(sistema.pesquisarCatequisandosPorTurma("CA-01", admin)));
        }

        @Test
        @DisplayName("pode ser encontrado pelo nome e removido")
        void encontraERemove() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Ana Clara", "ana.clara"), admin);

            assertEquals(1, sistema.pesquisarCatequisandoPorNome("ana", admin).size());

            sistema.removerCatequisando("CQS001", admin);

            assertTrue(sistema.pesquisarCatequisandosAguardandoTurma(admin).isEmpty());
        }

        @Test
        @DisplayName("não pertence a nenhuma turma na pesquisa por turma do catequisando")
        void semTurmaNaPesquisa() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Ana Clara", "ana.clara"), admin);

            assertThrows(TurmaNaoEncontradaException.class,
                    () -> sistema.pesquisarTurmaPorCatequisando("CQS001", admin));
        }
    }

    @Nested
    @DisplayName("Definir a turma")
    class DefinirTurma {

        @Test
        @DisplayName("definir uma turma Adulto não exige responsável")
        void adultoSemResponsavel() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Dani", "dani"), admin);

            sistema.transferirCatequisando("CQS001", "CA-01", admin);

            Catequisando dani = sistema.pesquisarCatequisandoPorId("CQS001", admin);
            assertFalse(dani.isAguardandoTurma());
            assertEquals("CA-01", dani.getTurma().getIdTurma());
            assertTrue(sistema.pesquisarCatequisandosAguardandoTurma(admin).isEmpty());
            assertEquals(List.of("CQS001"), ids(sistema.pesquisarCatequisandosPorTurma("CA-01", admin)));
        }

        @Test
        @DisplayName("Infantil e Jovem exigem responsável; recusada a definição, ele continua aguardando")
        void exigeResponsavelNaInfantilENoJovem() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Ana", "ana"), admin);

            IllegalArgumentException infantilRecusada = assertThrows(IllegalArgumentException.class,
                    () -> sistema.transferirCatequisando("CQS001", "INF-01", admin));
            assertTrue(infantilRecusada.getMessage().contains("responsável"));

            assertThrows(IllegalArgumentException.class,
                    () -> sistema.transferirCatequisando("CQS001", "CJ-01", admin));

            assertTrue(sistema.pesquisarCatequisandoPorId("CQS001", admin).isAguardandoTurma());
        }

        @Test
        @DisplayName("depois de incluir o responsável pela edição, a turma pode ser definida")
        void incluiResponsavelEDefine() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Ana", "ana"), admin);

            sistema.atualizarCatequisando("CQS001", "83966660000", 9,
                    List.of(new VinculoResponsavel(paula(), "Mãe")), admin);
            sistema.transferirCatequisando("CQS001", "INF-01", admin);

            assertEquals("INF-01", sistema.pesquisarCatequisandoPorId("CQS001", admin).getTurma().getIdTurma());
            assertEquals("Paula Lima", sistema.pesquisarResponsavelPorId("RESP-PAULA", admin).getNome());
        }

        @Test
        @DisplayName("editar um catequisando que aguarda turma não exige responsável")
        void editarSemExigirResponsavel() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Ana", "ana"), admin);

            sistema.atualizarCatequisando("CQS001", "83900001111", 10, List.of(), admin);

            Catequisando ana = sistema.pesquisarCatequisandoPorId("CQS001", admin);
            assertEquals("83900001111", ana.getTelefone());
            assertEquals(10, ana.getIdade());
            assertTrue(ana.isAguardandoTurma());
        }

        @Test
        @DisplayName("turma que não existe é recusada, e ele continua aguardando")
        void turmaInexistente() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Dani", "dani"), admin);

            assertThrows(TurmaNaoEncontradaException.class,
                    () -> sistema.transferirCatequisando("CQS001", "XX-99", admin));

            assertTrue(sistema.pesquisarCatequisandoPorId("CQS001", admin).isAguardandoTurma());
        }

        @Test
        @DisplayName("depois de definida, as regras de troca de turma voltam a valer")
        void depoisValemAsRegrasDeTransferencia() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Dani", "dani"), admin);
            sistema.transferirCatequisando("CQS001", "CA-01", admin);

            assertThrows(IllegalArgumentException.class,
                    () -> sistema.transferirCatequisando("CQS001", "CA-01", admin)); // mesma turma
            assertThrows(IllegalArgumentException.class,
                    () -> sistema.transferirCatequisando("CQS001", "CJ-01", admin)); // Jovem exige responsável

            assertEquals("CA-01", sistema.pesquisarCatequisandoPorId("CQS001", admin).getTurma().getIdTurma());
        }
    }

    @Nested
    @DisplayName("Acesso ao sistema")
    class Acesso {

        @Test
        @DisplayName("enquanto aguarda turma, não entra no sistema nem com o código certo")
        void naoEntraEnquantoAguarda() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Dani Alves", "dani.alves"), admin);

            assertFalse(sistema.autenticarUsuario("dani.alves", "ZZZZ-0000"));
        }

        @Test
        @DisplayName("o administrador não consegue gerar código para quem aguarda turma")
        void semCodigoEnquantoAguarda() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Dani Alves", "dani.alves"), admin);

            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> sistema.redefinirSenha("CQS001", "NOVO-1234", admin));

            assertTrue(e.getMessage().contains("aguarda turma"));
        }

        @Test
        @DisplayName("ao ganhar turma Adulto, o administrador gera o código e a pessoa entra")
        void ganhaAcessoNoAdulto() {
            sistema.cadastrarCatequisando(semTurma("CQS001", "Dani Alves", "dani.alves"), admin);
            sistema.transferirCatequisando("CQS001", "CA-01", admin);

            sistema.redefinirSenha("CQS001", "NOVO-1234", admin);

            assertTrue(sistema.autenticarUsuario("dani.alves", "NOVO-1234"));
            assertTrue(sistema.pesquisarUsuarioPorLogin("dani.alves").isSenhaProvisoria());
        }

        @Test
        @DisplayName("ao ganhar turma Infantil, continua sem acesso próprio")
        void infantilContinuaSemAcesso() {
            Catequisando ana = semTurma("CQS001", "Ana Clara", "ana.clara");
            ana.adicionarResponsavel(paula(), "Mãe");
            sistema.cadastrarCatequisando(ana, admin);

            sistema.transferirCatequisando("CQS001", "INF-01", admin);

            assertFalse(sistema.autenticarUsuario("ana.clara", "ZZZZ-0000"));
            assertThrows(IllegalArgumentException.class,
                    () -> sistema.redefinirSenha("CQS001", "NOVO-1234", admin));
            assertTrue(sistema.autenticarUsuario("paula.lima", "K7M2-9QXA"));
        }
    }

    @Nested
    @DisplayName("Notícias, atividades e visão da turma")
    class Publicacoes {

        private Catequisando aguardando;

        @BeforeEach
        void cadastra() {
            aguardando = semTurma("CQS001", "Dani Alves", "dani.alves");
            sistema.cadastrarCatequisando(aguardando, admin);

            sistema.cadastrarNoticia(
                    new Noticia("N1", "Missa de abertura", "Domingo às 9h", TipoNoticia.values()[0], admin, null),
                    admin);
            sistema.cadastrarNoticia(
                    new Noticia("N2", "Aviso do Crisma Adulto", "Fichas até sexta", TipoNoticia.values()[1], admin, adulto),
                    admin);
            atividades.cadastrarAtividade("ATV-01", "Ler o Evangelho", "Lucas 1", null, "CA-01",
                    sistema.pesquisarCatequistaPorId("CAT003", admin));
        }

        @Test
        @DisplayName("quem aguarda turma vê só as notícias gerais")
        void veSoNoticiasGerais() {
            List<String> ids = sistema.pesquisarNoticiasDisponiveisPara(aguardando).stream()
                    .map(Noticia::getIdNoticia).collect(Collectors.toList());

            assertEquals(List.of("N1"), ids);
        }

        @Test
        @DisplayName("quem aguarda turma não tem atividades")
        void semAtividades() {
            assertTrue(atividades.pesquisarAtividadesDisponiveisPara(aguardando).isEmpty());
        }

        @Test
        @DisplayName("ao ganhar a turma, passa a ver as notícias e as atividades dela")
        void ganhaAsPublicacoesDaTurma() {
            sistema.transferirCatequisando("CQS001", "CA-01", admin);

            Catequisando dani = sistema.pesquisarCatequisandoPorId("CQS001", admin);

            assertEquals(2, sistema.pesquisarNoticiasDisponiveisPara(dani).size());
            assertEquals(1, atividades.pesquisarAtividadesDisponiveisPara(dani).size());
        }

        @Test
        @DisplayName("o resumo de uma turma não inclui quem ainda aguarda turma")
        void resumoNaoIncluiOsQueAguardam() {
            ResumoDaTurma resumo = sistema.resumirTurma("CA-01", admin);

            assertEquals(0, resumo.getTotalDeCatequisandos());
        }

        @Test
        @DisplayName("o responsável vê o filho que aguarda turma, e as atividades dele vêm vazias")
        void responsavelVeOFilho() {
            Catequisando ana = semTurma("CQS002", "Ana Clara", "ana.clara");
            ana.adicionarResponsavel(paula(), "Mãe");
            sistema.cadastrarCatequisando(ana, admin);

            List<Catequisando> filhos = sistema.pesquisarCatequisandosPorResponsavel("RESP-PAULA", admin);

            assertEquals(List.of("CQS002"), ids(filhos));
            assertTrue(filhos.get(0).isAguardandoTurma());
            assertTrue(atividades.pesquisarAtividadesDisponiveisPara(filhos.get(0)).isEmpty());
        }
    }
}