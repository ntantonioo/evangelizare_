package ui.telas;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import model.AcaoAuditada;
import model.RegistroDeAuditoria;
import model.ResultadoAuditoria;
import model.Usuario;
import service.auditoria.AuditoriaService;
import ui.Console;

/**
 * Consulta ao registro de ações: quem cadastrou, alterou, transferiu ou removeu o quê,
 * e quando. Só o administrador chega aqui (e o serviço confere de novo).
 */
public class TelaAuditoria {

    private static final int POR_PAGINA = 15;
    private static final DateTimeFormatter FORMATO_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final AuditoriaService auditoria;
    private final Console console;

    public TelaAuditoria(AuditoriaService auditoria, Console console) {
        this.auditoria = auditoria;
        this.console = console;
    }

    public void consultar(Usuario operador) {
        System.out.println("\n========== REGISTRO DE AÇÕES ==========");

        System.out.print("Nome ou ID de quem fez ou de quem sofreu a ação (em branco = todos): ");
        String texto = console.lerTexto().trim();

        System.out.print("A partir de (dd/mm/aaaa, em branco = desde o início): ");
        LocalDate de = console.lerDataOpcional();

        System.out.print("Até (dd/mm/aaaa, em branco = até hoje): ");
        LocalDate ate = console.lerDataOpcional();

        List<RegistroDeAuditoria> registros;

        try {
            registros = auditoria.pesquisarRegistrosDeAuditoria(texto, de, ate, operador);
        } catch (IllegalArgumentException e) { // inclui AcessoNegadoException
            System.out.println("Não foi possível consultar: " + e.getMessage());
            return;
        }

        if (registros.isEmpty()) {
            System.out.println("Nenhum registro encontrado.");
            return;
        }

        System.out.println("Registros encontrados: " + registros.size()
                + " (do mais recente para o mais antigo)");

        for (int i = 0; i < registros.size(); i++) {
            exibir(registros.get(i));

            boolean fimDaPagina = (i + 1) % POR_PAGINA == 0;
            boolean haMais = i + 1 < registros.size();

            if (fimDaPagina && haMais) {
                System.out.print("\nEnter para ver mais, ou 0 para voltar: ");

                if (console.lerTexto().trim().equals("0")) {
                    return;
                }
            }
        }
    }

    private void exibir(RegistroDeAuditoria registro) {
        System.out.println("--------------------------------------------------");
        System.out.println(
                "#" + registro.getOrdem() + "  " + registro.getQuando().format(FORMATO_HORA)
                        + "  " + quem(registro));

        if (registro.getResultado() == ResultadoAuditoria.NEGADO) {
            System.out.println("   NEGADO: tentou " + registro.getAcao().getPedido()
                    + (eventoDoProprioUsuario(registro.getAcao()) ? "" : ": " + alvo(registro)));
        } else {
            System.out.println("   " + registro.getAcao().getDescricao()
                    + (eventoDoProprioUsuario(registro.getAcao()) ? "" : ": " + alvo(registro)));
        }

        if (registro.getDetalhe() != null && !registro.getDetalhe().isBlank()) {
            System.out.println("   " + registro.getDetalhe());
        }
    }

    // entrar e sair já dizem tudo sobre a pessoa na primeira linha: o alvo seria repetir o nome
    private static boolean eventoDoProprioUsuario(AcaoAuditada acao) {
        return acao == AcaoAuditada.LOGIN
                || acao == AcaoAuditada.LOGIN_FALHOU
                || acao == AcaoAuditada.LOGIN_BLOQUEADO
                || acao == AcaoAuditada.LOGOUT;
    }

    private static String quem(RegistroDeAuditoria registro) {
        String nome = registro.getNomeOperador() == null
                ? "(pessoa não identificada)"
                : registro.getNomeOperador();

        return nome + " [" + rotulo(registro.getPerfilOperador()) + "]";
    }

    private static String rotulo(String perfil) {
        String minusculo = perfil.toLowerCase();

        return Character.toUpperCase(minusculo.charAt(0)) + minusculo.substring(1);
    }

    private static String alvo(RegistroDeAuditoria registro) {
        String nome = registro.getNomeAlvo();
        String id = registro.getIdAlvo();

        if (nome == null && id == null) {
            return "(sem identificação)";
        }

        if (nome == null) {
            return abreviar(id);
        }

        return id == null || nome.contains(id) ? nome : nome + " (" + abreviar(id) + ")";
    }

    // IDs gerados pelo sistema sao longos (UUID): mostra so o comeco, que basta para rastrear
    private static String abreviar(String id) {
        return id.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
                ? id.substring(0, 8)
                : id;
    }
}