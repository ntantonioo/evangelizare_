import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import exception.AcessoNegadoException;
import exception.CatequisandoNaoEncontradoException;
import exception.NoticiaNaoEncontradaException;
import exception.TurmaNaoEncontradaException;
import model.*;
import service.SistemaEvangelizareMap;
import service.atividade.AtividadeServiceMap;

/**
 * Quem enxerga o quê, conferido pelo próprio serviço.
 *
 * Administrador e coordenador veem tudo. Catequista: a própria turma. Catequisando: ele
 * mesmo (não os colegas). Responsável: os filhos. O cenário cruza famílias e turmas de
 * propósito: a Paula tem filhos em duas turmas; o Caio aguarda turma; Dani e Eva são
 * colegas na Crisma Adulto.
 */

class SistemaEvangelizareMapConsultasTest {

    static {
        // Deixa o hash de senha rápido nos testes (só afeta esta execução).
        System.setProperty("evangelizare.hash.iteracoes", "1000");
    }

    private static final Clock RELOGIO =
            Clock.fixed(Instant.parse("2026-11-04T12:00:00Z"), ZoneOffset.UTC);

    private SistemaEvangelizareMap sistema;
    private AtividadeServiceMap atividades;
    private Administrador admin;
    private Catequista coordenador, maria, joao, lia, rosa;
    private Catequisando ana, beto, duda, caio, dani, eva;
    private Responsavel paula, jose, gil;
    private Atividade atividadeDaMaria;

    @BeforeEach
    void setUp() {
        sistema = new SistemaEvangelizareMap(RELOGIO);
        atividades = new AtividadeServiceMap(sistema, RELOGIO);

        admin = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        sistema.cadastrarAdministradorInicial(admin);

        Catequista c0 = new Catequista("CAT000", "Antonio Silva", "83988880000", 45, "senha123", "2012");
        Catequista c1 = new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015");
        Catequista c2 = new Catequista("CAT002", "João Pereira", "83988880002", 35, "senha123", "2019");
        Catequista c4 = new Catequista("CAT004", "Lia Matos", "83988880004", 29, "senha123", "2021");
        Catequista c3 = new Catequista("CAT003", "Rosa Lima", "83988880003", 50, "senha123", "2010");

        for (Catequista c : List.of(c0, c1, c2, c4, c3)) {
            sistema.cadastrarCatequista(c, admin);
        }
        sistema.definirCoordenador("CAT000", true, admin);

        Turma infantil = new Turma("INF-01", TipoTurma.CATEQUESE, c1);
        Turma jovem = new Turma("CJ-01", TipoTurma.CRISMA_JOVEM, c2);
        jovem.adicionarCatequista(c4);
        Turma adulto = new Turma("CA-01", TipoTurma.CRISMA_ADULTO, c3);
        sistema.cadastrarTurma(infantil, admin);
        sistema.cadastrarTurma(jovem, admin);
        sistema.cadastrarTurma(adulto, admin);

        Responsavel rp = new Responsavel("RESP-PAULA", "Paula Lima", "83977770000", 40, "K7M2-9QXA");
        rp.setLogin("paula.lima");
        Responsavel rj = new Responsavel("RESP-JOSE", "José Alves", "83977771111", 42, "K7M2-9QXB");
        rj.setLogin("jose.alves");
        Responsavel rg = new Responsavel("RESP-GIL", "Gil Rocha", "83977772222", 44, "K7M2-9QXC");
        rg.setLogin("gil.rocha");

        Catequisando a = catequisando("CQS001", "Ana Clara", infantil);
        a.adicionarResponsavel(rp, "Mãe");
        sistema.cadastrarCatequisando(a, admin);

        Catequisando d = catequisando("CQS004", "Duda Lima", jovem);
        d.adicionarResponsavel(rp, "Mãe"); // a Paula tem filhos em duas turmas
        sistema.cadastrarCatequisando(d, admin);

        Catequisando b = catequisando("CQS002", "Beto Alves", jovem);
        b.adicionarResponsavel(rj, "Pai");
        sistema.cadastrarCatequisando(b, admin);

        Catequisando c = catequisando("CQS003", "Caio Rocha", null); // aguarda turma
        c.adicionarResponsavel(rg, "Pai");
        sistema.cadastrarCatequisando(c, admin);

        sistema.cadastrarCatequisando(catequisando("CQS005", "Dani Alves", adulto), admin);
        sistema.cadastrarCatequisando(catequisando("CQS006", "Eva Dias", adulto), admin);

        // Todos os operadores são os objetos cadastrados no sistema.
        coordenador = (Catequista) sistema.pesquisarUsuarioPorLogin("CAT000");
        maria = (Catequista) sistema.pesquisarUsuarioPorLogin("CAT001");
        joao = (Catequista) sistema.pesquisarUsuarioPorLogin("CAT002");
        lia = (Catequista) sistema.pesquisarUsuarioPorLogin("CAT004");
        rosa = (Catequista) sistema.pesquisarUsuarioPorLogin("CAT003");
        ana = (Catequisando) sistema.pesquisarUsuarioPorLogin("ana.clara");
        beto = (Catequisando) sistema.pesquisarUsuarioPorLogin("beto.alves");
        duda = (Catequisando) sistema.pesquisarUsuarioPorLogin("duda.lima");
        caio = (Catequisando) sistema.pesquisarUsuarioPorLogin("caio.rocha");
        dani = (Catequisando) sistema.pesquisarUsuarioPorLogin("dani.alves");
        eva = (Catequisando) sistema.pesquisarUsuarioPorLogin("eva.dias");
        paula = (Responsavel) sistema.pesquisarUsuarioPorLogin("paula.lima");
        jose = (Responsavel) sistema.pesquisarUsuarioPorLogin("jose.alves");
        gil = (Responsavel) sistema.pesquisarUsuarioPorLogin("gil.rocha");

        sistema.cadastrarNoticia(
                new Noticia("N1", "Missa de abertura", "Domingo às 9h", TipoNoticia.values()[0], admin, null),
                admin);
        sistema.cadastrarNoticia(
                new Noticia("N2", "Aviso do Infantil", "Traga o caderno", TipoNoticia.values()[0], admin,
                        sistema.pesquisarTurmaPorId("INF-01", admin).get(0)),
                admin);

        atividadeDaMaria = atividades.cadastrarAtividade(
                "ATV-01", "Desenhar a Sagrada Família", "Em casa", LocalDate.of(2026, 12, 1), "INF-01", maria);
    }

    private static Catequisando catequisando(String id, String nome, Turma turma) {
        Catequisando c = new Catequisando(id, nome, "83966660000", turma == null ? 9 : 16, "ZZZZ-0000", turma);
        c.setLogin(nome.toLowerCase().replace(' ', '.'));
        return c;
    }

    private static List<String> ids(List<Catequisando> lista) {
        return lista.stream().map(Catequisando::getId).sorted().collect(Collectors.toList());
    }

    private static List<String> idsDeCatequistas(List<Catequista> lista) {
        return lista.stream().map(Catequista::getId).sorted().collect(Collectors.toList());
    }

    private static List<String> idsDeTurmas(List<Turma> lista) {
        return lista.stream().map(Turma::getIdTurma).sorted().collect(Collectors.toList());
    }

    @Nested
    @DisplayName("Administrador e coordenador")
    class AdministradorEcoordenador {

        @Test
        @DisplayName("veem todos os catequisandos, inclusive quem aguarda turma")
        void veemTodos() {
            for (Usuario op : new Usuario[]{admin, coordenador}) {
                assertEquals(List.of("CQS001", "CQS002", "CQS003", "CQS004", "CQS005", "CQS006"),
                        ids(sistema.pesquisarCatequisandoPorNome("", op)));
                assertEquals(List.of("CQS003"), ids(sistema.pesquisarCatequisandosAguardandoTurma(op)));
                assertEquals("Caio Rocha", sistema.pesquisarCatequisandoPorId("CQS003", op).getNome());
            }
        }

        @Test
        @DisplayName("veem todos os catequistas, responsáveis, turmas e usuários")
        void veemTudo() {
            for (Usuario op : new Usuario[]{admin, coordenador}) {
                assertEquals(5, sistema.pesquisarCatequistaPorNome("", op).size());
                assertEquals(3, sistema.pesquisarResponsavelPorNome("", op).size());
                assertEquals(1, sistema.pesquisarTurmaPorTipo("CATEQUESE", op).size());
                assertEquals(List.of("CJ-01"), idsDeTurmas(sistema.pesquisarTurmaPorId("CJ-01", op)));
                assertEquals(List.of("CJ-01"),
                        idsDeTurmas(sistema.pesquisarTurmaPorCatequista("CAT002", op)));
                assertEquals(15, sistema.pesquisarUsuarioPorNome("", op).size());
                assertEquals("Maria Souza", sistema.pesquisarUsuarioPorId("CAT001", op).getNome());
            }
        }

        @Test
        @DisplayName("o que não existe é 'não encontrado' para eles")
        void naoEncontrado() {
            assertThrows(CatequisandoNaoEncontradoException.class,
                    () -> sistema.pesquisarCatequisandoPorId("NAO-EXISTE", admin));
            assertThrows(TurmaNaoEncontradaException.class,
                    () -> sistema.pesquisarTurmaPorId("NAO-EXISTE", admin));
            assertThrows(NoticiaNaoEncontradaException.class,
                    () -> sistema.pesquisarNoticiaPorId("NAO-EXISTE", admin));
            assertNull(sistema.pesquisarUsuarioPorId("NAO-EXISTE", admin));
        }
    }

    @Nested
    @DisplayName("Catequista (Maria, turma INF-01)")
    class CatequistaDaTurma {

        @Test
        @DisplayName("vê só os catequisandos da própria turma")
        void soOsDaPropriaTurma() {
            assertEquals(List.of("CQS001"), ids(sistema.pesquisarCatequisandoPorNome("", maria)));
            assertEquals(List.of("CQS001"), ids(sistema.pesquisarCatequisandosPorTurma("INF-01", maria)));
            assertTrue(sistema.pesquisarCatequisandosPorTurma("CJ-01", maria).isEmpty());
            assertEquals("Ana Clara", sistema.pesquisarCatequisandoPorId("CQS001", maria).getNome());
        }

        @Test
        @DisplayName("catequisando de outra turma, sem turma ou inexistente: a resposta é a mesma")
        void recusasIguais() {
            AcessoNegadoException outraTurma = assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarCatequisandoPorId("CQS002", maria));
            AcessoNegadoException semTurma = assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarCatequisandoPorId("CQS003", maria));
            AcessoNegadoException inexistente = assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarCatequisandoPorId("NAO-EXISTE", maria));

            assertEquals(outraTurma.getMessage(), semTurma.getMessage());
            assertEquals(outraTurma.getMessage(), inexistente.getMessage());
            assertInstanceOf(IllegalArgumentException.class, outraTurma);
        }

        @Test
        @DisplayName("a lista de quem aguarda turma é só do administrador")
        void listaDeEspera() {
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarCatequisandosAguardandoTurma(maria));
        }

        @Test
        @DisplayName("vê os responsáveis dos seus catequisandos, mas só os filhos que são da sua turma")
        void responsaveis() {
            assertEquals(1, sistema.pesquisarResponsavelPorNome("", maria).size());
            assertEquals("Paula Lima", sistema.pesquisarResponsavelPorId("RESP-PAULA", maria).getNome());
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarResponsavelPorId("RESP-JOSE", maria));

            // a Paula também é mãe da Duda (outra turma): a Maria só enxerga a Ana
            assertEquals(List.of("CQS001"),
                    ids(sistema.pesquisarCatequisandosPorResponsavel("RESP-PAULA", maria)));
            assertTrue(sistema.pesquisarCatequisandosPorResponsavel("RESP-JOSE", maria).isEmpty());
            assertTrue(sistema.pesquisarCatequisandosPorResponsavel("NAO-EXISTE", maria).isEmpty());
        }

        @Test
        @DisplayName("vê a própria turma e a si mesma, não as outras")
        void turmasECatequistas() {
            assertEquals(List.of("INF-01"), idsDeTurmas(sistema.pesquisarTurmaPorId("INF-01", maria)));
            assertThrows(AcessoNegadoException.class, () -> sistema.pesquisarTurmaPorId("CJ-01", maria));
            assertEquals(List.of("INF-01"), idsDeTurmas(sistema.pesquisarTurmaPorTipo("CATEQUESE", maria)));
            assertThrows(TurmaNaoEncontradaException.class,
                    () -> sistema.pesquisarTurmaPorTipo("CRISMA_JOVEM", maria));
            assertEquals(List.of("INF-01"), idsDeTurmas(sistema.pesquisarTurmaPorCatequista("CAT001", maria)));
            assertTrue(sistema.pesquisarTurmaPorCatequista("CAT002", maria).isEmpty());
            assertEquals(List.of("INF-01"), idsDeTurmas(sistema.pesquisarTurmaPorCatequisando("CQS001", maria)));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarTurmaPorCatequisando("CQS004", maria));

            assertEquals(List.of("CAT001"), idsDeCatequistas(sistema.pesquisarCatequistaPorNome("", maria)));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarCatequistaPorId("CAT002", maria));
        }

        @Test
        @DisplayName("os dois catequistas de uma turma enxergam um ao outro, e não os de fora")
        void colegasDeTurma() {
            assertEquals(List.of("CAT002", "CAT004"), idsDeCatequistas(sistema.pesquisarCatequistaPorNome("", joao)));
            assertEquals(List.of("CAT002", "CAT004"), idsDeCatequistas(sistema.pesquisarCatequistaPorNome("", lia)));
            assertEquals(List.of("CQS002", "CQS004"), ids(sistema.pesquisarCatequisandoPorNome("", joao)));
            assertEquals(List.of("CQS002", "CQS004"), ids(sistema.pesquisarCatequisandoPorNome("", lia)));
        }

        @Test
        @DisplayName("os dados de usuário são só os dele mesmo")
        void usuarios() {
            assertEquals("Maria Souza", sistema.pesquisarUsuarioPorId("CAT001", maria).getNome());
            assertThrows(AcessoNegadoException.class, () -> sistema.pesquisarUsuarioPorId("ADM001", maria));
            assertThrows(AcessoNegadoException.class, () -> sistema.pesquisarUsuarioPorId("NAO-EXISTE", maria));
            assertEquals(1, sistema.pesquisarUsuarioPorNome("", maria).size());
        }
    }

    @Nested
    @DisplayName("Catequisando com acesso próprio (Dani, Crisma Adulto)")
    class CatequisandoComAcesso {

        @Test
        @DisplayName("vê só ele mesmo: nem os colegas da mesma turma")
        void naoVeOsColegas() {
            assertEquals(List.of("CQS005"), ids(sistema.pesquisarCatequisandoPorNome("", dani)));
            assertEquals(List.of("CQS005"), ids(sistema.pesquisarCatequisandosPorTurma("CA-01", dani)));
            assertEquals("Dani Alves", sistema.pesquisarCatequisandoPorId("CQS005", dani).getNome());
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarCatequisandoPorId("CQS006", dani)); // a colega Eva
        }

        @Test
        @DisplayName("vê a própria turma e os catequistas dela, e mais nada")
        void turmaECatequistas() {
            assertEquals(List.of("CA-01"), idsDeTurmas(sistema.pesquisarTurmaPorId("CA-01", dani)));
            assertThrows(AcessoNegadoException.class, () -> sistema.pesquisarTurmaPorId("INF-01", dani));
            assertEquals(List.of("CA-01"), idsDeTurmas(sistema.pesquisarTurmaPorCatequisando("CQS005", dani)));

            assertEquals(List.of("CAT003"), idsDeCatequistas(sistema.pesquisarCatequistaPorNome("", dani)));
            assertThrows(AcessoNegadoException.class, () -> sistema.pesquisarCatequistaPorId("CAT001", dani));
        }

        @Test
        @DisplayName("não vê responsáveis, nem a lista de espera")
        void semResponsaveis() {
            assertTrue(sistema.pesquisarResponsavelPorNome("", dani).isEmpty());
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarResponsavelPorId("RESP-PAULA", dani));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarCatequisandosAguardandoTurma(dani));
        }
    }

    @Nested
    @DisplayName("Responsável")
    class ResponsavelDosFilhos {

        @Test
        @DisplayName("a Paula vê os dois filhos, mesmo em turmas diferentes, e só eles")
        void veOsFilhos() {
            assertEquals(List.of("CQS001", "CQS004"),
                    ids(sistema.pesquisarCatequisandosPorResponsavel("RESP-PAULA", paula)));
            assertEquals(List.of("CQS001", "CQS004"), ids(sistema.pesquisarCatequisandoPorNome("", paula)));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarCatequisandoPorId("CQS002", paula)); // filho do José
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarCatequisandoPorId("CQS003", paula)); // aguarda turma, de outra família
            assertTrue(sistema.pesquisarCatequisandosPorResponsavel("RESP-JOSE", paula).isEmpty());
        }

        @Test
        @DisplayName("vê as turmas e os catequistas dos filhos, não os de outras turmas")
        void turmasECatequistasDosFilhos() {
            assertEquals(List.of("CJ-01"), idsDeTurmas(sistema.pesquisarTurmaPorId("CJ-01", paula)));
            assertEquals(List.of("INF-01"), idsDeTurmas(sistema.pesquisarTurmaPorId("INF-01", paula)));
            assertThrows(AcessoNegadoException.class, () -> sistema.pesquisarTurmaPorId("CA-01", paula));
            assertEquals(List.of("CJ-01"), idsDeTurmas(sistema.pesquisarTurmaPorCatequisando("CQS004", paula)));

            assertEquals(List.of("CAT001", "CAT002", "CAT004"),
                    idsDeCatequistas(sistema.pesquisarCatequistaPorNome("", paula)));
            assertThrows(AcessoNegadoException.class, () -> sistema.pesquisarCatequistaPorId("CAT003", paula));
        }

        @Test
        @DisplayName("só vê o próprio cadastro de responsável")
        void soAsiMesmo() {
            assertEquals(1, sistema.pesquisarResponsavelPorNome("", paula).size());
            assertEquals("Paula Lima", sistema.pesquisarResponsavelPorId("RESP-PAULA", paula).getNome());
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarResponsavelPorId("RESP-JOSE", paula));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarUsuarioPorId("CAT001", paula));
        }

        @Test
        @DisplayName("o responsável do filho que aguarda turma vê esse filho, sem turma")
        void filhoQueAguarda() {
            assertEquals(List.of("CQS003"),
                    ids(sistema.pesquisarCatequisandosPorResponsavel("RESP-GIL", gil)));
            assertTrue(sistema.pesquisarCatequisandoPorId("CQS003", gil).isAguardandoTurma());
            assertThrows(TurmaNaoEncontradaException.class,
                    () -> sistema.pesquisarTurmaPorCatequisando("CQS003", gil));
            assertThrows(AcessoNegadoException.class,
                    () -> sistema.pesquisarCatequisandosAguardandoTurma(gil)); // a lista inteira, não
        }
    }

    @Nested
    @DisplayName("Notícias e atividades")
    class NoticiasEAtividades {

        @Test
        @DisplayName("a notícia geral é de todos; a de turma, só de quem é da turma")
        void noticias() {
            assertEquals("Missa de abertura", sistema.pesquisarNoticiaPorId("N1", dani).getTitulo());
            assertEquals("Missa de abertura", sistema.pesquisarNoticiaPorId("N1", paula).getTitulo());

            assertEquals("Aviso do Infantil", sistema.pesquisarNoticiaPorId("N2", maria).getTitulo());
            assertEquals("Aviso do Infantil", sistema.pesquisarNoticiaPorId("N2", ana).getTitulo());
            assertThrows(AcessoNegadoException.class, () -> sistema.pesquisarNoticiaPorId("N2", joao));
            assertThrows(AcessoNegadoException.class, () -> sistema.pesquisarNoticiaPorId("N2", dani));
            assertThrows(AcessoNegadoException.class, () -> sistema.pesquisarNoticiaPorId("NAO-EXISTE", dani));
        }

        @Test
        @DisplayName("a busca por tipo só traz o que o usuário pode ver")
        void noticiasPorTipo() {
            TipoNoticia tipo = TipoNoticia.values()[0];

            assertEquals(2, sistema.pesquisarNoticiaPorTipo(tipo, admin).size());
            assertEquals(2, sistema.pesquisarNoticiaPorTipo(tipo, maria).size());
            assertEquals(1, sistema.pesquisarNoticiaPorTipo(tipo, joao).size());
            assertEquals(1, sistema.pesquisarNoticiaPorTipo(tipo, dani).size());
        }

        @Test
        @DisplayName("a atividade é de quem é da turma dela; para os demais, não existe")
        void atividade() {
            assertEquals("Desenhar a Sagrada Família",
                    atividades.pesquisarAtividadePorId("ATV-01", admin).getTitulo());
            assertEquals("Desenhar a Sagrada Família",
                    atividades.pesquisarAtividadePorId("ATV-01", maria).getTitulo());
            assertEquals("Desenhar a Sagrada Família",
                    atividades.pesquisarAtividadePorId("ATV-01", ana).getTitulo());

            assertThrows(AcessoNegadoException.class, () -> atividades.pesquisarAtividadePorId("ATV-01", joao));
            assertThrows(AcessoNegadoException.class, () -> atividades.pesquisarAtividadePorId("ATV-01", dani));
            assertThrows(AcessoNegadoException.class, () -> atividades.pesquisarAtividadePorId("ATV-01", paula));
            assertThrows(AcessoNegadoException.class,
                    () -> atividades.pesquisarAtividadePorId("NAO-EXISTE", joao));
            assertThrows(exception.AtividadeNaoEncontradaException.class,
                    () -> atividades.pesquisarAtividadePorId("NAO-EXISTE", admin));
        }
    }

    @Nested
    @DisplayName("Operador inválido")
    class OperadorInvalido {

        private List<Executable> consultas(Usuario op) {
            List<Executable> c = new ArrayList<>();
            c.add(() -> sistema.pesquisarUsuarioPorId("CAT001", op));
            c.add(() -> sistema.pesquisarUsuarioPorNome("", op));
            c.add(() -> sistema.pesquisarResponsavelPorId("RESP-PAULA", op));
            c.add(() -> sistema.pesquisarResponsavelPorNome("", op));
            c.add(() -> sistema.pesquisarCatequistaPorId("CAT001", op));
            c.add(() -> sistema.pesquisarCatequistaPorNome("", op));
            c.add(() -> sistema.pesquisarCatequisandoPorId("CQS001", op));
            c.add(() -> sistema.pesquisarCatequisandoPorNome("", op));
            c.add(() -> sistema.pesquisarCatequisandosPorTurma("INF-01", op));
            c.add(() -> sistema.pesquisarCatequisandosAguardandoTurma(op));
            c.add(() -> sistema.pesquisarCatequisandosPorResponsavel("RESP-PAULA", op));
            c.add(() -> sistema.pesquisarTurmaPorId("INF-01", op));
            c.add(() -> sistema.pesquisarTurmaPorTipo("CATEQUESE", op));
            c.add(() -> sistema.pesquisarTurmaPorCatequista("CAT001", op));
            c.add(() -> sistema.pesquisarTurmaPorCatequisando("CQS001", op));
            c.add(() -> sistema.pesquisarNoticiaPorId("N1", op));
            c.add(() -> sistema.pesquisarNoticiaPorTipo(TipoNoticia.values()[0], op));
            c.add(() -> atividades.pesquisarAtividadePorId("ATV-01", op));
            return c;
        }

        private void todasRecusadasPara(Usuario operador) {
            for (Executable consulta : consultas(operador)) {
                assertThrows(AcessoNegadoException.class, consulta);
            }
        }

        @Test
        @DisplayName("sem operador, nenhuma consulta responde")
        void semOperador() {
            // (as de atividade validam o usuário com a exceção própria do serviço)
            List<Executable> todas = consultas(null);

            for (int i = 0; i < todas.size() - 1; i++) {
                assertThrows(AcessoNegadoException.class, todas.get(i));
            }

            assertThrows(IllegalArgumentException.class, todas.get(todas.size() - 1));
        }

        @Test
        @DisplayName("uma cópia do administrador (mesmo ID, outro objeto) não consulta nada")
        void copiaDoAdministrador() {
            Administrador copia = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");

            for (Executable consulta : consultas(copia).subList(0, 17)) {
                assertThrows(AcessoNegadoException.class, consulta);
            }
        }

        @Test
        @DisplayName("um administrador que não está cadastrado não consulta nada")
        void naoCadastrado() {
            Administrador intruso = new Administrador("ADM666", "Intruso", "83911110000", 30, "intruso123");

            for (Executable consulta : consultas(intruso).subList(0, 17)) {
                assertThrows(AcessoNegadoException.class, consulta);
            }
        }
    }

    @Nested
    @DisplayName("Verificações sem operador")
    class VerificacoesSemOperador {

        @Test
        @DisplayName("existeUsuarioCadastrado só aceita o próprio objeto cadastrado")
        void existeUsuarioCadastrado() {
            assertTrue(sistema.existeUsuarioCadastrado(maria));
            assertTrue(sistema.existeUsuarioCadastrado(admin));
            assertFalse(sistema.existeUsuarioCadastrado(null));
            assertFalse(sistema.existeUsuarioCadastrado(
                    new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015")));
        }

        @Test
        @DisplayName("existeUsuario e existeTurma respondem só sim ou não")
        void existe() {
            assertTrue(sistema.existeUsuario("CAT001"));
            assertFalse(sistema.existeUsuario("NAO-EXISTE"));
            assertFalse(sistema.existeUsuario(null));
            assertTrue(sistema.existeTurma("INF-01"));
            assertFalse(sistema.existeTurma("NAO-EXISTE"));
            assertFalse(sistema.existeTurma(null));
        }

        @Test
        @DisplayName("o login continua funcionando sem operador")
        void login() {
            assertTrue(sistema.existeAdministrador());
            assertSame(maria, sistema.pesquisarUsuarioPorLogin("CAT001"));
            assertTrue(sistema.autenticarUsuario("ADM001", "admin1234"));
        }
    }

    @Nested
    @DisplayName("Recusa de leitura não grava no banco")
    class Persistencia {

        @TempDir
        Path pasta;

        @Test
        @DisplayName("uma consulta recusada não altera o banco")
        void consultaRecusadaNaoGrava() {
            Path arquivo = pasta.resolve("consultas.db");

            try (PersistenciaTest.Programa p = new PersistenciaTest.Programa(arquivo)) {
                Administrador adm = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
                p.sistema.cadastrarAdministradorInicial(adm);

                Catequista c1 = new Catequista("CAT001", "Maria Souza", "83988880001", 40, "senha123", "2015");
                Catequista c2 = new Catequista("CAT002", "João Pereira", "83988880002", 35, "senha123", "2019");
                p.sistema.cadastrarCatequista(c1, adm);
                p.sistema.cadastrarCatequista(c2, adm);
                p.sistema.cadastrarTurma(new Turma("INF-01", TipoTurma.CATEQUESE, c1), adm);
                p.sistema.cadastrarTurma(new Turma("CJ-01", TipoTurma.CRISMA_JOVEM, c2), adm);

                long gravadas = p.repositorio.linhasAlteradasNaUltimaSincronizacao();

                Usuario maria = p.sistema.pesquisarUsuarioPorLogin("CAT001");
                assertThrows(AcessoNegadoException.class, () -> p.sistema.pesquisarTurmaPorId("CJ-01", maria));
                assertThrows(AcessoNegadoException.class, () -> p.sistema.pesquisarCatequistaPorId("CAT002", maria));

                assertEquals(gravadas, p.repositorio.linhasAlteradasNaUltimaSincronizacao(),
                        "continua sendo a gravação anterior");
            }
        }
    }
}