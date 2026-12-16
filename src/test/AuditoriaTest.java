import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import exception.AcessoNegadoException;
import model.*;
import service.SistemaEvangelizare;
import service.SistemaEvangelizareMap;
import service.atividade.AtividadeService;
import service.atividade.AtividadeServiceMap;
import service.auditoria.AuditoriaAutomatica;
import service.auditoria.AuditoriaServiceMap;

/**
 * Registro de ações: quem fez o quê, sobre quem ou o quê, e quando.
 * Aqui sem banco de dados (a persistência é testada em PersistenciaAuditoriaTest).
 */
class AuditoriaTest {

    static {
        // Deixa o hash de senha rápido nos testes (só afeta esta execução).
        System.setProperty("evangelizare.hash.iteracoes", "1000");
    }

    private RelogioMutavel relogio;
    private SistemaEvangelizareMap base;
    private AuditoriaServiceMap registro;
    private SistemaEvangelizare s;          // o sistema, com o registro de ações ligado
    private AtividadeService atividades;    // idem, para as atividades
    private Administrador admin;

    @BeforeEach
    void setUp() {
        relogio = new RelogioMutavel("2026-11-02T10:00:00Z");
        base = new SistemaEvangelizareMap(relogio);
        AtividadeServiceMap atividadesBase = new AtividadeServiceMap(base, relogio);
        registro = new AuditoriaServiceMap(base, relogio);

        AuditoriaAutomatica auditada = new AuditoriaAutomatica(registro, base, atividadesBase);
        s = auditada.envolver(SistemaEvangelizare.class, base);
        atividades = auditada.envolver(AtividadeService.class, atividadesBase);

        admin = new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234");
        s.cadastrarAdministradorInicial(admin);
    }

    private static Catequista catequista(String id, String nome) {
        return new Catequista(id, nome, "83988880000", 40, "senha123", "2015");
    }

    private static Catequisando adulto(String id, String nome, Turma turma) {
        Catequisando c = new Catequisando(id, nome, "83966660000", 30, "ZZZZ-0000", turma);
        c.setLogin(nome.toLowerCase().replace(' ', '.'));
        return c;
    }

    private List<RegistroDeAuditoria> todos() {
        return registro.listarRegistros();
    }

    private RegistroDeAuditoria ultimo() {
        List<RegistroDeAuditoria> lista = todos();
        return lista.get(lista.size() - 1);
    }

    // T0do o texto de um registro, para conferir que certos segredos nunca aparecem nele.
    private static String texto(RegistroDeAuditoria r) {
        return String.join("|",
                String.valueOf(r.getQuando()), String.valueOf(r.getIdOperador()),
                String.valueOf(r.getNomeOperador()), r.getPerfilOperador(), r.getAcao().name(),
                r.getTipoAlvo(), String.valueOf(r.getIdAlvo()), String.valueOf(r.getNomeAlvo()),
                r.getResultado().name(), String.valueOf(r.getDetalhe()));
    }

    @Nested
    @DisplayName("O registro (uma linha)")
    class UmRegistro {

        private RegistroDeAuditoria novo(int ordem, LocalDateTime quando, String perfil,
                                         AcaoAuditada acao, String tipo, ResultadoAuditoria resultado) {
            return new RegistroDeAuditoria(ordem, quando, "ADM001", "Administrador", perfil,
                    acao, tipo, "X1", "Fulano", resultado, null);
        }

        @Test
        @DisplayName("guarda o que recebe")
        void guarda() {
            LocalDateTime agora = LocalDateTime.of(2026, 11, 2, 10, 0);
            RegistroDeAuditoria r = new RegistroDeAuditoria(7, agora, "ADM001", "Administrador",
                    "ADMINISTRADOR", AcaoAuditada.REMOVER_CATEQUISANDO, "CATEQUISANDO", "CQS001",
                    "Ana Clara", ResultadoAuditoria.SUCESSO, "obs");

            assertEquals(7, r.getOrdem());
            assertEquals(agora, r.getQuando());
            assertEquals("Ana Clara", r.getNomeAlvo());
            assertEquals("obs", r.getDetalhe());
        }

        @Test
        @DisplayName("operador, alvo e detalhe podem faltar; o resto é obrigatório")
        void obrigatorios() {
            LocalDateTime agora = LocalDateTime.of(2026, 11, 2, 10, 0);

            assertDoesNotThrow(() -> new RegistroDeAuditoria(1, agora, null, null, "DESCONHECIDO",
                    AcaoAuditada.REMOVER_TURMA, "TURMA", null, null, ResultadoAuditoria.NEGADO, null));

            assertThrows(IllegalArgumentException.class, () -> novo(0, agora, "ADMINISTRADOR",
                    AcaoAuditada.REMOVER_TURMA, "TURMA", ResultadoAuditoria.SUCESSO));
            assertThrows(IllegalArgumentException.class, () -> novo(1, null, "ADMINISTRADOR",
                    AcaoAuditada.REMOVER_TURMA, "TURMA", ResultadoAuditoria.SUCESSO));
            assertThrows(IllegalArgumentException.class, () -> novo(1, agora, " ",
                    AcaoAuditada.REMOVER_TURMA, "TURMA", ResultadoAuditoria.SUCESSO));
            assertThrows(IllegalArgumentException.class, () -> novo(1, agora, "ADMINISTRADOR",
                    null, "TURMA", ResultadoAuditoria.SUCESSO));
            assertThrows(IllegalArgumentException.class, () -> novo(1, agora, "ADMINISTRADOR",
                    AcaoAuditada.REMOVER_TURMA, "", ResultadoAuditoria.SUCESSO));
            assertThrows(IllegalArgumentException.class, () -> novo(1, agora, "ADMINISTRADOR",
                    AcaoAuditada.REMOVER_TURMA, "TURMA", null));
        }

        @Test
        @DisplayName("toda ação tem texto para o que foi feito e para o que se tentou fazer")
        void textosDasAcoes() {
            for (AcaoAuditada acao : AcaoAuditada.values()) {
                assertFalse(acao.getDescricao().isBlank(), acao.name());
                assertFalse(acao.getPedido().isBlank(), acao.name());
            }
        }
    }

    @Nested
    @DisplayName("O que é anotado")
    class Gravacao {

        @Test
        @DisplayName("o primeiro administrador: ele mesmo é quem fez")
        void primeiroAdministrador() {
            assertEquals(1, todos().size());

            RegistroDeAuditoria r = todos().get(0);
            assertEquals(1, r.getOrdem());
            assertEquals(AcaoAuditada.CADASTRAR_ADMINISTRADOR_INICIAL, r.getAcao());
            assertEquals("ADM001", r.getIdOperador());
            assertEquals("Administrador", r.getNomeOperador());
            assertEquals("ADMINISTRADOR", r.getPerfilOperador());
            assertEquals("ADMINISTRADOR", r.getTipoAlvo());
            assertEquals("ADM001", r.getIdAlvo());
            assertEquals(ResultadoAuditoria.SUCESSO, r.getResultado());
            assertEquals(LocalDateTime.of(2026, 11, 2, 10, 0), r.getQuando());
        }

        @Test
        @DisplayName("quem cadastrou, o quê, e quando")
        void cadastro() {
            relogio.ir("2026-11-02T14:30:15Z");
            s.cadastrarCatequista(catequista("CAT001", "Maria Souza"), admin);

            RegistroDeAuditoria r = ultimo();
            assertEquals(AcaoAuditada.CADASTRAR_CATEQUISTA, r.getAcao());
            assertEquals("ADM001", r.getIdOperador());
            assertEquals("Administrador", r.getNomeOperador());
            assertEquals("CATEQUISTA", r.getTipoAlvo());
            assertEquals("CAT001", r.getIdAlvo());
            assertEquals("Maria Souza", r.getNomeAlvo());
            assertEquals(LocalDateTime.of(2026, 11, 2, 14, 30, 15), r.getQuando());
        }

        @Test
        @DisplayName("quem foi removido continua com nome no registro")
        void remocaoGuardaONome() {
            Catequista rosa = catequista("CAT003", "Rosa Lima");
            s.cadastrarCatequista(rosa, admin);
            Turma adulto = new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa);
            s.cadastrarTurma(adulto, admin);
            s.cadastrarCatequisando(adulto("CQS001", "Dani Alves", adulto), admin);

            s.removerCatequisando("CQS001", admin);

            RegistroDeAuditoria r = ultimo();
            assertEquals(AcaoAuditada.REMOVER_CATEQUISANDO, r.getAcao());
            assertEquals("CQS001", r.getIdAlvo());
            assertEquals("Dani Alves", r.getNomeAlvo());
            assertNull(base.pesquisarUsuarioPorId("CQS001", admin), "a pessoa já não existe no sistema");
        }

        @Test
        @DisplayName("turma e notícia: identificação e título")
        void turmaENoticia() {
            Catequista rosa = catequista("CAT003", "Rosa Lima");
            s.cadastrarCatequista(rosa, admin);
            s.cadastrarTurma(new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa), admin);

            assertEquals("CA-01", ultimo().getIdAlvo());
            assertEquals("CA-01", ultimo().getNomeAlvo());
            assertEquals("TURMA", ultimo().getTipoAlvo());

            s.cadastrarNoticia(new Noticia("N1", "Missa de abertura", "Domingo às 9h",
                    TipoNoticia.values()[0], admin, null), admin);

            assertEquals(AcaoAuditada.CADASTRAR_NOTICIA, ultimo().getAcao());
            assertEquals("Missa de abertura", ultimo().getNomeAlvo());

            s.removerNoticia("N1", admin);

            assertEquals(AcaoAuditada.REMOVER_NOTICIA, ultimo().getAcao());
            assertEquals("Missa de abertura", ultimo().getNomeAlvo(), "o título vem de antes da remoção");

            s.removerTurma("CA-01", admin);

            assertEquals(AcaoAuditada.REMOVER_TURMA, ultimo().getAcao());
            assertEquals("CA-01", ultimo().getNomeAlvo());
        }

        @Test
        @DisplayName("turma: o registro mostra o nome escolhido, e o ID continua no registro")
        void turmaComNome() {
            Catequista rosa = catequista("CAT003", "Rosa Lima");
            s.cadastrarCatequista(rosa, admin);

            s.cadastrarTurma(new Turma("8f14e45f-ceea-467f-a8d9-0123456789ab",
                    "Crisma Adulto 2026 - sábado", TipoTurma.CRISMA_ADULTO, rosa), admin);

            assertEquals("Crisma Adulto 2026 - sábado", ultimo().getNomeAlvo());
            assertEquals("8f14e45f-ceea-467f-a8d9-0123456789ab", ultimo().getIdAlvo());

            s.editarTurma(new Turma("8f14e45f-ceea-467f-a8d9-0123456789ab",
                    "Crisma Adulto 2026 - noite", TipoTurma.CRISMA_ADULTO, rosa), admin);

            assertEquals(AcaoAuditada.EDITAR_TURMA, ultimo().getAcao());
            assertEquals("Crisma Adulto 2026 - noite", ultimo().getNomeAlvo(), "o nome novo");

            s.removerTurma("8f14e45f-ceea-467f-a8d9-0123456789ab", admin);

            assertEquals("Crisma Adulto 2026 - noite", ultimo().getNomeAlvo(), "o nome de antes da remoção");
        }

        @Test
        @DisplayName("transferências e coordenação trazem um detalhe curto, sem dados pessoais")
        void detalhes() {
            Catequista rosa = catequista("CAT003", "Rosa Lima");
            Catequista joao = catequista("CAT002", "João Pereira");
            s.cadastrarCatequista(rosa, admin);
            s.cadastrarCatequista(joao, admin);
            Turma ca = new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa);
            Turma cj = new Turma("CJ-01", TipoTurma.CRISMA_ADULTO, joao);
            s.cadastrarTurma(ca, admin);
            s.cadastrarTurma(cj, admin);
            s.cadastrarCatequisando(adulto("CQS001", "Dani Alves", ca), admin);

            s.transferirCatequisando("CQS001", "CJ-01", admin);

            assertEquals(AcaoAuditada.TRANSFERIR_CATEQUISANDO, ultimo().getAcao());
            assertEquals("Dani Alves", ultimo().getNomeAlvo());
            assertEquals("turma de destino: CJ-01", ultimo().getDetalhe());

            s.definirCoordenador("CAT002", true, admin);

            assertEquals(AcaoAuditada.DEFINIR_COORDENADOR, ultimo().getAcao());
            assertEquals("João Pereira", ultimo().getNomeAlvo());
            assertEquals("passou a coordenador", ultimo().getDetalhe());

            s.definirCoordenador("CAT002", false, admin);

            assertEquals("deixou de ser coordenador", ultimo().getDetalhe());
        }

        @Test
        @DisplayName("o catequista coordenador aparece como COORDENADOR; o comum, como CATEQUISTA")
        void perfis() {
            Catequista maria = catequista("CAT001", "Maria Souza");
            Catequista rosa = catequista("CAT003", "Rosa Lima");
            s.cadastrarCatequista(maria, admin);
            s.cadastrarCatequista(rosa, admin);
            s.definirCoordenador("CAT001", true, admin);
            Catequista coord = (Catequista) base.pesquisarUsuarioPorLogin("CAT001");
            Catequista comum = (Catequista) base.pesquisarUsuarioPorLogin("CAT003");

            s.cadastrarTurma(new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa), coord);
            assertEquals("COORDENADOR", ultimo().getPerfilOperador());

            Turma ca = base.pesquisarTurmaPorId("CA-01", admin).get(0);
            s.cadastrarCatequisando(adulto("CQS001", "Dani Alves", ca), comum);
            assertEquals("CATEQUISTA", ultimo().getPerfilOperador());
            assertEquals("Rosa Lima", ultimo().getNomeOperador());
        }

        @Test
        @DisplayName("senhas e códigos de acesso nunca entram no registro")
        void semSegredos() {
            Catequista maria = catequista("CAT001", "Maria Souza");
            s.cadastrarCatequista(maria, admin);

            s.redefinirSenha("CAT001", "ABCD-2345", admin);
            assertEquals(AcaoAuditada.REDEFINIR_SENHA, ultimo().getAcao());
            assertEquals("Maria Souza", ultimo().getNomeAlvo());

            s.alterarSenha("ADM001", "admin1234", "SenhaNova987");
            assertEquals(AcaoAuditada.ALTERAR_SENHA, ultimo().getAcao());

            String tudo = todos().stream().map(AuditoriaTest::texto).collect(Collectors.joining("\n"));

            for (String segredo : List.of("ABCD-2345", "SenhaNova987", "admin1234", "senha123",
                    "83999999999", "83988880000")) {
                assertFalse(tudo.contains(segredo), "o registro não pode conter: " + segredo);
            }
        }

        @Test
        @DisplayName("quem troca a própria senha é, ele mesmo, o operador")
        void alterarSenha() {
            s.alterarSenha("ADM001", "admin1234", "SenhaNova987");

            RegistroDeAuditoria r = ultimo();
            assertEquals("ADM001", r.getIdOperador());
            assertEquals("Administrador", r.getNomeOperador());
            assertEquals("ADMINISTRADOR", r.getPerfilOperador());
            assertEquals("ADM001", r.getIdAlvo());
        }

        @Test
        @DisplayName("atividades: o título e quem publicou, alterou e removeu")
        void atividadesDoCatequista() {
            Catequista rosa = catequista("CAT003", "Rosa Lima");
            s.cadastrarCatequista(rosa, admin);
            s.cadastrarTurma(new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa), admin);
            Catequista operadora = (Catequista) base.pesquisarUsuarioPorLogin("CAT003");

            atividades.cadastrarAtividade("ATV-01", "Ler o Evangelho", "Lucas 1", null, "CA-01", operadora);

            RegistroDeAuditoria publicou = ultimo();
            assertEquals(AcaoAuditada.CADASTRAR_ATIVIDADE, publicou.getAcao());
            assertEquals("ATIVIDADE", publicou.getTipoAlvo());
            assertEquals("ATV-01", publicou.getIdAlvo());
            assertEquals("Ler o Evangelho", publicou.getNomeAlvo());
            assertEquals("Rosa Lima", publicou.getNomeOperador());

            atividades.atualizarAtividade("ATV-01", "Ler o Evangelho de Lucas", "Lucas 1 a 3", null, operadora);

            assertEquals(AcaoAuditada.ATUALIZAR_ATIVIDADE, ultimo().getAcao());
            assertEquals("Ler o Evangelho", ultimo().getNomeAlvo(), "o título de antes da alteração");

            atividades.removerAtividade("ATV-01", operadora);

            assertEquals(AcaoAuditada.REMOVER_ATIVIDADE, ultimo().getAcao());
            assertEquals("Ler o Evangelho de Lucas", ultimo().getNomeAlvo());
        }

        @Test
        @DisplayName("a ordem cresce de um em um, e a hora acompanha o relógio")
        void ordemEHora() {
            relogio.ir("2026-11-02T10:00:00Z");
            s.cadastrarCatequista(catequista("CAT001", "Maria Souza"), admin);
            relogio.ir("2026-11-03T08:15:00Z");
            s.cadastrarCatequista(catequista("CAT002", "João Pereira"), admin);

            assertEquals(List.of(1, 2, 3),
                    todos().stream().map(RegistroDeAuditoria::getOrdem).collect(Collectors.toList()));
            assertEquals(LocalDateTime.of(2026, 11, 3, 8, 15), todos().get(2).getQuando());
        }
    }

    @Nested
    @DisplayName("O que NÃO é anotado, e as tentativas negadas")
    class NegadasEIgnoradas {

        private Catequista rosa;
        private Turma adulto;

        @BeforeEach
        void cenario() {
            rosa = catequista("CAT003", "Rosa Lima");
            s.cadastrarCatequista(rosa, admin);
            adulto = new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa);
            s.cadastrarTurma(adulto, admin);
            rosa = (Catequista) base.pesquisarUsuarioPorLogin("CAT003");
        }

        @Test
        @DisplayName("tentativa sem permissão vira um registro NEGADO, e nada muda")
        void negada() {
            int antes = todos().size();

            assertThrows(AcessoNegadoException.class, () -> s.removerTurma("CA-01", rosa));

            assertEquals(antes + 1, todos().size());
            RegistroDeAuditoria r = ultimo();
            assertEquals(ResultadoAuditoria.NEGADO, r.getResultado());
            assertEquals(AcaoAuditada.REMOVER_TURMA, r.getAcao());
            assertEquals("Rosa Lima", r.getNomeOperador());
            assertEquals("CATEQUISTA", r.getPerfilOperador());
            assertEquals("CA-01", r.getIdAlvo());
            assertDoesNotThrow(() -> base.pesquisarTurmaPorId("CA-01", admin), "a turma continua lá");
        }

        @Test
        @DisplayName("sem operador identificado: o registro existe, com perfil DESCONHECIDO")
        void semOperador() {
            assertThrows(AcessoNegadoException.class,
                    () -> s.cadastrarCatequista(catequista("CAT009", "Intrusa"), null));

            RegistroDeAuditoria r = ultimo();
            assertEquals(ResultadoAuditoria.NEGADO, r.getResultado());
            assertNull(r.getIdOperador());
            assertNull(r.getNomeOperador());
            assertEquals("DESCONHECIDO", r.getPerfilOperador());
            assertEquals("Intrusa", r.getNomeAlvo());
        }

        @Test
        @DisplayName("dados inválidos (erro de preenchimento) não entram no registro")
        void dadosInvalidos() {
            int antes = todos().size();

            // o ID já existe: erro de validação, não de permissão
            assertThrows(IllegalArgumentException.class,
                    () -> s.cadastrarCatequista(catequista("CAT003", "Outra Rosa"), admin));

            assertEquals(antes, todos().size());
        }

        @Test
        @DisplayName("consultas e a sugestão de login não entram no registro")
        void consultas() {
            int antes = todos().size();

            s.pesquisarUsuarioPorId("CAT003", admin);
            s.pesquisarCatequistaPorNome("", admin);
            s.pesquisarTurmaPorId("CA-01", admin);
            s.existeAdministrador();
            s.autenticarUsuario("ADM001", "admin1234");
            s.sugerirLogin("Maria Souza");
            assertThrows(AcessoNegadoException.class, () -> s.pesquisarUsuarioPorId("ADM001", rosa));

            assertEquals(antes, todos().size());
        }

        @Test
        @DisplayName("uma operação que o serviço aceita mas que depois falha por regra não é anotada")
        void falhaDeRegra() {
            int antes = todos().size();

            // a turma tem só um catequista: remover o catequista é recusado por regra
            assertThrows(IllegalArgumentException.class, () -> s.removerCatequista("CAT003", admin));

            assertEquals(antes, todos().size());
        }
    }

    @Nested
    @DisplayName("Consulta ao registro")
    class Consulta {

        private Catequista rosa;
        private Catequista operadora;

        @BeforeEach
        void cenario() {
            // dia 1: o administrador monta a turma
            relogio.ir("2026-11-02T10:00:00Z");
            rosa = catequista("CAT003", "Rosa Lima");
            s.cadastrarCatequista(rosa, admin);                                         // 2
            Turma adulto = new Turma("CA-01", TipoTurma.CRISMA_ADULTO, rosa);
            s.cadastrarTurma(adulto, admin);                                            // 3
            operadora = (Catequista) base.pesquisarUsuarioPorLogin("CAT003");

            // dia 2: um cadastro e uma tentativa negada
            relogio.ir("2026-11-03T09:00:00Z");
            s.cadastrarCatequisando(adulto("CQS001", "Dani Alves", adulto), admin);     // 4
            assertThrows(AcessoNegadoException.class, () -> s.removerTurma("CA-01", operadora)); // 5

            // dia 3: a catequista remove o catequisando da turma dela
            relogio.ir("2026-11-04T18:45:00Z");
            s.removerCatequisando("CQS001", operadora);                                 // 6
        }

        private List<Integer> ordens(List<RegistroDeAuditoria> lista) {
            return lista.stream().map(RegistroDeAuditoria::getOrdem).collect(Collectors.toList());
        }

        @Test
        @DisplayName("sem filtro: tudo, do mais recente para o mais antigo")
        void tudo() {
            assertEquals(List.of(6, 5, 4, 3, 2, 1),
                    ordens(registro.pesquisarRegistrosDeAuditoria(null, null, null, admin)));
            assertEquals(6, registro.pesquisarRegistrosDeAuditoria("  ", null, null, admin).size());
        }

        @Test
        @DisplayName("por nome: de quem fez ou de quem sofreu a ação, sem diferenciar maiúsculas")
        void porNome() {
            assertEquals(List.of(6, 4), ordens(registro.pesquisarRegistrosDeAuditoria("DANI", null, null, admin)));
            assertEquals(List.of(6, 5, 2), ordens(registro.pesquisarRegistrosDeAuditoria("rosa", null, null, admin)));
            assertEquals(List.of(), ordens(registro.pesquisarRegistrosDeAuditoria("ninguém", null, null, admin)));
        }

        @Test
        @DisplayName("por ID, de quem fez ou de quem sofreu a ação")
        void porId() {
            assertEquals(List.of(5, 3), ordens(registro.pesquisarRegistrosDeAuditoria("CA-01", null, null, admin)));
            assertEquals(List.of(6, 5, 2), ordens(registro.pesquisarRegistrosDeAuditoria("CAT003", null, null, admin)));
        }

        @Test
        @DisplayName("por período, com as duas datas incluídas")
        void porPeriodo() {
            LocalDate dia1 = LocalDate.of(2026, 11, 2);
            LocalDate dia2 = LocalDate.of(2026, 11, 3);
            LocalDate dia3 = LocalDate.of(2026, 11, 4);

            assertEquals(List.of(6, 5, 4), ordens(registro.pesquisarRegistrosDeAuditoria(null, dia2, null, admin)));
            assertEquals(List.of(3, 2, 1), ordens(registro.pesquisarRegistrosDeAuditoria(null, null, dia1, admin)));
            assertEquals(List.of(5, 4), ordens(registro.pesquisarRegistrosDeAuditoria(null, dia2, dia2, admin)));
            assertEquals(List.of(6), ordens(registro.pesquisarRegistrosDeAuditoria(null, dia3, dia3, admin)));
            assertEquals(List.of(6, 4), ordens(registro.pesquisarRegistrosDeAuditoria("dani", dia2, dia3, admin)));
        }

        @Test
        @DisplayName("data final antes da inicial é recusada")
        void periodoInvertido() {
            assertThrows(IllegalArgumentException.class, () -> registro.pesquisarRegistrosDeAuditoria(
                    null, LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 2), admin));
        }

        @Test
        @DisplayName("o administrador e o coordenador consultam; os demais, não")
        void quemPodeConsultar() {
            s.definirCoordenador("CAT003", true, admin);

            assertEquals(7, registro.pesquisarRegistrosDeAuditoria(null, null, null, admin).size());
            assertEquals(7, registro.pesquisarRegistrosDeAuditoria(null, null, null, operadora).size(),
                    "o coordenador consulta");

            Catequista comum = catequista("CAT004", "Lia Matos");
            s.cadastrarCatequista(comum, admin);
            Usuario lia = base.pesquisarUsuarioPorLogin("CAT004");

            assertThrows(AcessoNegadoException.class,
                    () -> registro.pesquisarRegistrosDeAuditoria(null, null, null, lia));
            assertThrows(AcessoNegadoException.class,
                    () -> registro.pesquisarRegistrosDeAuditoria(null, null, null, null));
            assertThrows(AcessoNegadoException.class, () -> registro.pesquisarRegistrosDeAuditoria(
                    null, null, null,
                    new Administrador("ADM001", "Administrador", "83999999999", 30, "admin1234")));
            assertThrows(AcessoNegadoException.class, () -> registro.pesquisarRegistrosDeAuditoria(
                    null, null, null,
                    new Administrador("ADM666", "Intruso", "83911110000", 30, "intruso123")));
        }

        @Test
        @DisplayName("consultar o registro não cria registro")
        void consultarNaoRegistra() {
            int antes = todos().size();

            registro.pesquisarRegistrosDeAuditoria(null, null, null, admin);

            assertEquals(antes, todos().size());
        }

        @Test
        @DisplayName("a lista devolvida é só para ler")
        void listaSoParaLer() {
            List<RegistroDeAuditoria> lista = registro.pesquisarRegistrosDeAuditoria(null, null, null, admin);

            assertThrows(UnsupportedOperationException.class, () -> lista.remove(0));
            assertThrows(UnsupportedOperationException.class, () -> registro.listarRegistros().remove(0));
        }

        @Test
        @DisplayName("restaurar recoloca os registros em ordem e continua a numeração")
        void restaurar() {
            List<RegistroDeAuditoria> lidos = new ArrayList<>(todos());
            java.util.Collections.reverse(lidos);

            AuditoriaServiceMap outro = new AuditoriaServiceMap(base, relogio);
            outro.restaurar(lidos);

            assertEquals(todos(), outro.listarRegistros());

            AuditoriaAutomatica auditada = new AuditoriaAutomatica(outro, base);
            SistemaEvangelizare sBis = auditada.envolver(SistemaEvangelizare.class, base);
            sBis.cadastrarCatequista(catequista("CAT008", "Nova"), admin);

            assertEquals(7, outro.listarRegistros().get(6).getOrdem());
        }
    }
}