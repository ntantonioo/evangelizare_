package ui;

import aplicacao.Aplicacao;
import model.Administrador;
import persistencia.PersistenciaException;
import service.SistemaEvangelizare;
import service.atividade.AtividadeService;
import service.auditoria.AuditoriaService;
import service.responsavel.ResponsavelService;
import ui.menus.MenuAdministrador;
import ui.menus.MenuCatequisando;
import ui.menus.MenuCatequista;
import ui.menus.MenuPrincipal;
import ui.menus.MenuResponsavel;
import ui.telas.*;

public class Main {

    public static void main(String[] args) {

        Aplicacao aplicacao;

        try {
            aplicacao = Aplicacao.abrir(Aplicacao.caminhoDoBanco());
        } catch (PersistenciaException e) {
            System.err.println("Não foi possível abrir o banco de dados: " + e.getMessage());
            System.err.println("O sistema não foi iniciado, para não colocar os dados em risco.");
            System.exit(1);
            return;
        }

        Runtime.getRuntime().addShutdownHook(new Thread(aplicacao::close));

        SistemaEvangelizare sistema = aplicacao.sistema();
        AtividadeService atividadeService = aplicacao.atividades();
        AuditoriaService auditoriaService = aplicacao.auditoria();
        ResponsavelService responsavelService = aplicacao.responsaveis();

        Console console = new Console();

        criarAdministradorPeloAmbiente(sistema);

        //TELAS

        TelaCatequista telaCatequista = new TelaCatequista(sistema, console);
        TelaCatequisando telaCatequisando = new TelaCatequisando(sistema, console);
        TelaTurma telaTurma = new TelaTurma(sistema, console);
        TelaNoticia telaNoticia = new TelaNoticia(sistema, console);

        TelaAtividade telaAtividade = new TelaAtividade(sistema, atividadeService, console);

        TelaResponsavel telaResponsavel = new TelaResponsavel(responsavelService);

        TelaSenha telaSenha = new TelaSenha(sistema, console);
        TelaAuditoria telaAuditoria = new TelaAuditoria(auditoriaService, console);

        //MENUS

        MenuAdministrador menuAdministrador = new MenuAdministrador(
                console, telaCatequista, telaTurma, telaNoticia, telaCatequisando, telaAtividade, telaSenha,
                telaAuditoria);
        MenuCatequista menuCatequista = new MenuCatequista(
                console, telaCatequisando, telaNoticia, telaAtividade, telaSenha);
        MenuCatequisando menuCatequisando = new MenuCatequisando(console, telaCatequisando, telaNoticia, telaAtividade, telaSenha);
        MenuResponsavel menuResponsavel = new MenuResponsavel(console, telaResponsavel, telaSenha);

        new MenuPrincipal(
                sistema, console, menuAdministrador, menuCatequista, menuCatequisando, menuResponsavel, telaSenha
        ).iniciar();
    }

    // Atalho para desenvolvimento: enquanto os dados ficam só na memória, o
    // primeiro acesso se repete a cada execução. Se a variável de ambiente
    // EVANGELIZARE_ADMIN_SENHA estiver definida, o administrador é criado com ela
    // (ID em EVANGELIZARE_ADMIN_ID, ou ADM001). A senha segue a política de senhas.
    private static void criarAdministradorPeloAmbiente(SistemaEvangelizare sistema) {
        String senha = System.getenv("EVANGELIZARE_ADMIN_SENHA");

        if (senha == null || senha.isBlank() || sistema.existeAdministrador()) {
            return;
        }

        String id = System.getenv("EVANGELIZARE_ADMIN_ID");

        if (id == null || id.isBlank()) {
            id = "ADM001";
        }

        try {
            sistema.cadastrarAdministradorInicial(
                    new Administrador(id.trim(), "Administrador", "00000000000", 30, senha)
            );
        } catch (IllegalArgumentException e) {
            System.err.println(
                    "EVANGELIZARE_ADMIN_SENHA ignorada: " + e.getMessage()
            );
        }
    }
}
