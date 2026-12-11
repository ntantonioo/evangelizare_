package ui.telas;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import exception.CatequisandoNaoEncontradoException;
import exception.CatequistaNaoEncontradoException;
import exception.TurmaNaoEncontradaException;
import model.*;
import security.GeradorDeCredenciais;
import service.SistemaEvangelizare;
import ui.Console;

public class TelaCatequisando {

    private static final int IDADE_MINIMA_RESPONSAVEL = 18;

    private final SistemaEvangelizare sistema;
    private final Console console;
    private final Seletor seletor;

    public TelaCatequisando(SistemaEvangelizare sistema, Console console) {
        this.sistema = sistema;
        this.console = console;
        this.seletor = new Seletor(console);
    }

    // CONSULTA DE CATEQUISANDOS

    public void consultar(Usuario operador) {
        System.out.println("\n========== CONSULTAR CATEQUISANDOS ==========");

        try {
            Turma turma = escolherTurmaDoOperador(operador);

            if (turma == null) {
                return;
            }

            List<Catequisando> catequisandos =
                    sistema.pesquisarCatequisandosPorTurma(turma.getIdTurma(), operador);

            if (catequisandos.isEmpty()) {
                System.out.println("Nenhum catequisando cadastrado nesta turma.");
                return;
            }

            System.out.println("\nCatequisandos da turma:");

            for (Catequisando c : catequisandos) {
                exibir(c);
            }

        } catch (CatequistaNaoEncontradoException e) {
            System.out.println("Erro: " + e.getMessage());
        }
    }

    private void exibir(Catequisando c) {
        System.out.println("------------------------------");
        System.out.println("Nome: " + c.getNome());
        System.out.println("Telefone: " + c.getTelefone());
        System.out.println("Idade: " + c.getIdade());

        if (c.isAguardandoTurma()) {
            System.out.println("Turma: aguardando definição");
            System.out.println("Acesso: ainda sem acesso (depende da turma)");
        } else {
            System.out.println(
                    "Acesso: " + (temAcessoProprio(c.getTurma())
                            ? "usuário " + c.getLogin()
                            : "sem acesso próprio (acompanhado pelos responsáveis)")
            );
        }

        System.out.println("\nResponsáveis:");

        if (c.getVinculos().isEmpty()) {
            System.out.println("Nenhum responsável cadastrado.");
            return;
        }

        for (VinculoResponsavel vinculo : c.getVinculos()) {
            Responsavel responsavel = vinculo.getResponsavel();

            System.out.println(
                    "- " + responsavel.getNome()
                            + " | " + vinculo.getParentesco()
                            + " | " + responsavel.getTelefone()
                            + " | usuário " + responsavel.getLogin()
            );
        }
    }

    // CONSULTAR MINHA TURMA

    public void consultarMinhaTurma(Catequisando catequisando) {
        Turma turma = catequisando.getTurma();

        System.out.println("\n========== MINHA TURMA ==========");

        if (turma == null) {
            System.out.println("Você não está associado a nenhuma turma.");
            return;
        }

        System.out.println("ID da turma: " + turma.getIdTurma());
        System.out.println("Tipo: " + turma.getTipoTurma());

        System.out.println("Catequistas responsáveis:");

        for (Catequista catequista : turma.getCatequistas()) {
            System.out.println(
                    "- " + catequista.getNome()
                            + " (" + catequista.getTelefone() + ")"
            );
        }
    }

    // CADASTRO DE CATEQUISANDO

    public void cadastrar(Usuario operador) {
        cadastrarCom(operador, false);
    }

    // Registra a família antes de a turma ser definida (mutirão de cadastro).
    public void cadastrarSemTurma(Usuario operador) {
        if (!operador.ehAdministrador()) {
            System.out.println(
                    "Somente o administrador pode registrar um catequisando sem turma.");
            return;
        }

        cadastrarCom(operador, true);
    }

    private void cadastrarCom(Usuario operador, boolean semTurma) {
        System.out.println(semTurma
                ? "\n========== REGISTRAR CATEQUISANDO (AGUARDANDO TURMA) =========="
                : "\n========== CADASTRO DE CATEQUISANDO ==========");

        try {
            Turma turma = null;

            if (semTurma) {
                System.out.println(
                        "A turma será definida depois, em \"Definir turma de quem aguarda\".");
            } else {
                turma = escolherTurmaDoOperador(operador);

                if (turma == null) {
                    return;
                }
            }

            System.out.println("Nome do catequisando: ");
            String nome = console.lerTexto();

            System.out.println("Telefone do catequisando: ");
            String telefone = console.lerTexto();

            System.out.println("Idade: ");
            int idade = console.lerInt();

            Set<String> loginsReservados = new HashSet<>();
            String login = lerLogin(nome, loginsReservados);

            // Criança da Catequese Infantil não entra no sistema: o código é gerado
            // só para cumprir o cadastro e ninguém o vê. Os demais recebem o código
            // de primeiro acesso, mostrado ao final.
            String codigo = GeradorDeCredenciais.novoCodigo();

            Catequisando novo = new Catequisando(
                    GeradorDeCredenciais.novoId(), nome, telefone, idade, codigo, turma
            );
            novo.setLogin(login);

            // Sem turma não há regra de turma a cumprir ainda: o responsável é opcional
            // agora e passa a ser exigido (Infantil e Jovem) quando a turma for definida.
            boolean exigeResponsavel = turma != null
                    && (turma.getTipoTurma() == TipoTurma.CATEQUESE
                    || turma.getTipoTurma() == TipoTurma.CRISMA_JOVEM);

            Map<String, String> codigosDosNovos = new LinkedHashMap<>();
            List<VinculoResponsavel> vinculos =
                    lerResponsaveis(operador, exigeResponsavel, codigosDosNovos, loginsReservados);

            for (VinculoResponsavel vinculo : vinculos) {
                novo.adicionarResponsavel(vinculo.getResponsavel(), vinculo.getParentesco());
            }

            sistema.cadastrarCatequisando(novo, operador);

            System.out.println("\nCatequisando cadastrado com sucesso!");

            if (semTurma) {
                System.out.println(
                        "Registrado como AGUARDANDO TURMA. O acesso próprio, se a turma permitir, "
                                + "é gerado quando a turma for definida."
                );
            } else if (temAcessoProprio(turma)) {
                Credenciais.exibir(novo.getNome(), login, codigo);
            } else {
                System.out.println(
                        "Esta criança não tem acesso próprio: quem acompanha é o responsável."
                );
            }

            exibirAcessosNovos(vinculos, codigosDosNovos);

        } catch (CatequistaNaoEncontradoException | TurmaNaoEncontradaException e) {

            System.out.println(e.getMessage());

        } catch (IllegalArgumentException e) {
            System.out.println("Não foi possível cadastrar: " + e.getMessage());
        }
    }

    // EDITAR CATEQUISANDO

    public void editar(Usuario operador) {
        System.out.println("\n========== EDITAR CATEQUISANDO ==========");

        try {
            Catequisando selecionado = escolherCatequisando(operador);

            if (selecionado == null) {
                return;
            }

            System.out.println("\nCatequisando: " + selecionado.getNome());

            System.out.print(
                    "Novo telefone (atual: " + selecionado.getTelefone() + "): "
            );
            String telefone = console.lerTexto().trim();

            System.out.print(
                    "Nova idade (atual: " + selecionado.getIdade() + "): "
            );
            int idade = console.lerInt();

            System.out.println("\nCadastre os responsáveis atualizados.");
            System.out.println(
                    "A lista atual será substituída pela nova lista informada."
            );

            // Quem aguarda turma ainda não tem regra de turma a cumprir.
            TipoTurma tipo = selecionado.isAguardandoTurma()
                    ? null
                    : selecionado.getTurma().getTipoTurma();

            boolean exigeResponsavel =
                    tipo == TipoTurma.CATEQUESE || tipo == TipoTurma.CRISMA_JOVEM;

            Map<String, String> codigosDosNovos = new LinkedHashMap<>();
            List<VinculoResponsavel> vinculos =
                    lerResponsaveis(operador, exigeResponsavel, codigosDosNovos, new HashSet<>());

            if (vinculos.isEmpty() && exigeResponsavel) {
                System.out.println("Esta turma exige pelo menos um responsável.");
                return;
            }

            sistema.atualizarCatequisando(
                    selecionado.getId(),
                    telefone,
                    idade,
                    vinculos,
                    operador
            );

            System.out.println("\nDados atualizados com sucesso!");

            exibirAcessosNovos(vinculos, codigosDosNovos);

        } catch (CatequistaNaoEncontradoException
                 | CatequisandoNaoEncontradoException e) {

            System.out.println("Erro: " + e.getMessage());

        } catch (IllegalArgumentException e) {
            System.out.println(
                    "Não foi possível atualizar: " + e.getMessage()
            );
        }
    }

    // REMOVER CATEQUISANDO

    public void remover(Usuario operador) {
        System.out.println("\n========== REMOVER CATEQUISANDO ==========");

        try {
            Catequisando selecionado = escolherCatequisando(operador);

            if (selecionado == null) {
                return;
            }

            System.out.println(
                    "Deseja realmente remover " + selecionado.getNome() + "? (S/N): "
            );

            if (!lerSimNao()) {
                System.out.println("Remoção cancelada");
                return;
            }

            sistema.removerCatequisando(selecionado.getId(), operador);

            System.out.println("Catequisando removido com sucesso!");

        } catch (CatequistaNaoEncontradoException
                 | CatequisandoNaoEncontradoException
                 | IllegalArgumentException e) {

            System.out.println(e.getMessage());
        }
    }

    // TRANSFERIR CATEQUISANDO / DEFINIR TURMA

    public void transferir(Usuario operador) {
        System.out.println("\n========== TRANSFERIR CATEQUISANDO ==========");

        Catequisando catequisando = seletor.buscarEEscolher(
                "catequisando",
                Seletor.buscaCatequisandos(sistema, operador),
                TelaCatequisando::descricao
        );

        if (catequisando == null) {
            System.out.println("Transferência cancelada.");
            return;
        }

        mudarTurma(operador, catequisando, "Transferência");
    }

    // Quem foi registrado sem turma recebe a turma aqui.
    public void definirTurma(Usuario operador) {
        System.out.println("\n========== DEFINIR TURMA DE QUEM AGUARDA ==========");

        if (sistema.pesquisarCatequisandosAguardandoTurma(operador).isEmpty()) {
            System.out.println("Nenhum catequisando aguardando turma.");
            return;
        }

        Catequisando catequisando = seletor.buscarEEscolher(
                "catequisando",
                Seletor.buscaCatequisandosAguardando(sistema, operador),
                TelaCatequisando::descricao
        );

        if (catequisando == null) {
            System.out.println("Definição cancelada.");
            return;
        }

        mudarTurma(operador, catequisando, "Definição");
    }

    public void consultarAguardandoTurma(Usuario operador) {
        System.out.println("\n========== CATEQUISANDOS AGUARDANDO TURMA ==========");

        List<Catequisando> aguardando = sistema.pesquisarCatequisandosAguardandoTurma(operador);

        if (aguardando.isEmpty()) {
            System.out.println("Nenhum catequisando aguardando turma.");
            return;
        }

        System.out.println("Total: " + aguardando.size());

        for (Catequisando c : aguardando) {
            exibir(c);
        }
    }

    private void mudarTurma(Usuario operador, Catequisando catequisando, String titulo) {
        Turma novaTurma = seletor.escolherTurma(sistema, "Turma de destino", operador);

        if (novaTurma == null) {
            System.out.println(titulo + " cancelada.");
            return;
        }

        boolean aguardava = catequisando.isAguardandoTurma();
        boolean ganhaAcesso = !temAcessoProprio(catequisando.getTurma())
                && temAcessoProprio(novaTurma);

        try {
            sistema.transferirCatequisando(catequisando.getId(), novaTurma.getIdTurma(), operador);

            System.out.println(aguardava
                    ? "Turma definida com sucesso!"
                    : "Catequisando transferido com sucesso!");

            if (ganhaAcesso) {
                liberarAcesso(operador, catequisando);
            } else if (aguardava) {
                System.out.println(
                        "Esta criança não tem acesso próprio: quem acompanha é o responsável.");
            }

        } catch (CatequisandoNaoEncontradoException
                 | TurmaNaoEncontradaException
                 | IllegalArgumentException e) {

            System.out.println("Não foi possível concluir: " + e.getMessage());

            if (aguardava && catequisando.getVinculos().isEmpty()) {
                System.out.println(
                        "Se faltar responsável, inclua um em \"Editar catequisando\" e tente de novo.");
            }
        }
    }

    // Quem passa a ter acesso próprio recebe agora o código de primeiro acesso.
    private void liberarAcesso(Usuario operador, Catequisando catequisando) {
        try {
            String codigo = GeradorDeCredenciais.novoCodigo();

            sistema.redefinirSenha(catequisando.getId(), codigo, operador);

            Credenciais.exibir(catequisando.getNome(), catequisando.getLogin(), codigo);

        } catch (IllegalArgumentException e) {
            System.out.println(
                    catequisando.getNome() + " agora pode ter acesso próprio, mas o código não pôde "
                            + "ser gerado agora (" + e.getMessage() + "). Use \"Redefinir senha de usuário\"."
            );
        }
    }

    private static String descricao(Catequisando c) {
        return c.getNome() + " | " + c.getTelefone() + " | "
                + (c.isAguardandoTurma() ? "aguardando turma" : "turma " + c.getTurma().getIdTurma());
    }

    // ESCOLHAS

    private Turma escolherTurmaDoOperador(Usuario operador) {
        if (operador.ehAdministrador()) {
            return seletor.escolherTurma(sistema, "Turmas", operador);
        }

        List<Turma> turmas = sistema.pesquisarTurmaPorCatequista(operador.getId(), operador);

        if (turmas.isEmpty()) {
            System.out.println("Você não possui turmas cadastradas.");
            return null;
        }

        return seletor.escolher(
                "Suas turmas",
                turmas,
                t -> t.getIdTurma() + " | " + t.getTipoTurma()
        );
    }

    private Catequisando escolherCatequisando(Usuario operador) {
        // O administrador procura a família por nome ou telefone, em todas as turmas.
        if (operador.ehAdministrador()) {
            return seletor.buscarEEscolher(
                    "catequisando",
                    Seletor.buscaCatequisandos(sistema, operador),
                    TelaCatequisando::descricao
            );
        }

        Turma turma = escolherTurmaDoOperador(operador);

        if (turma == null) {
            return null;
        }

        List<Catequisando> catequisandos =
                sistema.pesquisarCatequisandosPorTurma(turma.getIdTurma(), operador);

        if (catequisandos.isEmpty()) {
            System.out.println("Esta turma não possui catequisandos.");
            return null;
        }

        return seletor.escolher(
                "Catequisandos da turma",
                catequisandos,
                c -> c.getNome() + " | " + c.getTelefone()
        );
    }

    // Só a Catequese Infantil fica sem acesso próprio: o acesso é dos responsáveis.
    private boolean temAcessoProprio(Turma turma) {
        return turma != null && turma.getTipoTurma() != TipoTurma.CATEQUESE;
    }

    // RESPONSÁVEIS (usados no cadastro e na edição de catequisandos)

    // Lê os responsáveis do catequisando. Cada um pode ser uma conta que já
    // existe (escolhida pelo nome) ou uma conta nova, cadastrada junto. Os códigos
    // de primeiro acesso dos novos ficam em "codigosDosNovos" (ID -> código).
    private List<VinculoResponsavel> lerResponsaveis(
            Usuario operador,
            boolean obrigatorio,
            Map<String, String> codigosDosNovos,
            Set<String> loginsReservados) {

        List<VinculoResponsavel> vinculos = new ArrayList<>();

        boolean adicionar = true;

        // Nas turmas que não exigem responsáveis, o cadastro é opcional.
        if (!obrigatorio) {
            System.out.println("\nDeseja cadastrar responsáveis? (S/N): ");
            adicionar = lerSimNao();
        }

        while (adicionar) {
            System.out.println("\n--- RESPONSÁVEL ---");
            System.out.println("1 - Escolher um responsável já cadastrado");
            System.out.println("2 - Cadastrar um novo responsável");
            System.out.print("Escolha uma opção: ");

            int opcao = console.lerInt();
            Responsavel responsavel = null;

            if (opcao == 1) {
                responsavel = escolherResponsavelExistente(operador);
            } else if (opcao == 2) {
                responsavel = lerNovoResponsavel(codigosDosNovos, loginsReservados);
            } else {
                System.out.println("Opção inválida.");
            }

            if (responsavel != null) {
                adicionarVinculo(vinculos, responsavel);
            }

            System.out.println("\nDeseja adicionar outro responsável? (S/N): ");
            adicionar = lerSimNao();
        }

        return vinculos;
    }

    private void adicionarVinculo(
            List<VinculoResponsavel> vinculos, Responsavel responsavel) {

        boolean jaInformado = vinculos.stream()
                .anyMatch(v -> v.getResponsavel().getId().equals(responsavel.getId()));

        if (jaInformado) {
            System.out.println("Este responsável já foi informado.");
            return;
        }

        System.out.println("Parentesco com o catequisando: ");
        String parentesco = console.lerTexto();

        try {
            vinculos.add(new VinculoResponsavel(responsavel, parentesco));
        } catch (IllegalArgumentException e) {
            System.out.println("Não foi possível adicionar: " + e.getMessage());
        }
    }

    private Responsavel escolherResponsavelExistente(Usuario operador) {
        Responsavel responsavel = seletor.buscarEEscolher(
                "responsável",
                Seletor.buscaResponsaveis(sistema, operador),
                r -> r.getNome() + " | " + r.getTelefone() + " | usuário: " + r.getLogin()
        );

        if (responsavel != null) {
            System.out.println("Responsável escolhido: " + responsavel.getNome());
        }

        return responsavel;
    }

    private Responsavel lerNovoResponsavel(
            Map<String, String> codigosDosNovos, Set<String> loginsReservados) {

        System.out.println("Novo responsável (ele poderá entrar no sistema).");

        System.out.println("Nome: ");
        String nome = console.lerTexto();

        System.out.println("Telefone: ");
        String telefone = console.lerTexto();

        System.out.println("Idade: ");
        int idade = console.lerInt();

        if (idade < IDADE_MINIMA_RESPONSAVEL) {
            System.out.println("O responsável precisa ser maior de idade. Responsável não adicionado.");
            return null;
        }

        String login = lerLogin(nome, loginsReservados);
        String codigo = GeradorDeCredenciais.novoCodigo();

        try {
            Responsavel responsavel = new Responsavel(
                    GeradorDeCredenciais.novoId(), nome, telefone, idade, codigo
            );
            responsavel.setLogin(login);

            codigosDosNovos.put(responsavel.getId(), codigo);

            return responsavel;

        } catch (IllegalArgumentException e) {
            System.out.println("Não foi possível adicionar: " + e.getMessage());
            return null;
        }
    }

    // Depois que o cadastro deu certo, mostra o acesso de cada responsável novo.
    private void exibirAcessosNovos(
            List<VinculoResponsavel> vinculos, Map<String, String> codigosDosNovos) {

        for (VinculoResponsavel vinculo : vinculos) {
            String codigo = codigosDosNovos.get(vinculo.getResponsavel().getId());

            if (codigo != null) {
                Credenciais.exibir(
                        vinculo.getResponsavel().getNome(),
                        vinculo.getResponsavel().getLogin(),
                        codigo
                );
            }
        }
    }

    // Sugere um nome de usuário livre e deixa a pessoa aceitar ou digitar outro.
    // "reservados" guarda os logins já escolhidos neste mesmo formulário.
    private String lerLogin(String nome, Set<String> reservados) {
        String base = GeradorDeCredenciais.baseDeLogin(nome);
        String sugestao = base;
        int numero = 2;

        while (sistema.pesquisarUsuarioPorLogin(sugestao) != null
                || reservados.contains(sugestao.toLowerCase())) {
            sugestao = base + numero++;
        }

        System.out.println("Nome de usuário [" + sugestao + "] (Enter para aceitar): ");
        String digitado = console.lerTexto().trim();
        String escolhido = digitado.isEmpty() ? sugestao : digitado;

        reservados.add(escolhido.toLowerCase());

        return escolhido;
    }

    private boolean lerSimNao() {
        String resposta = console.lerTexto().trim();

        while (!resposta.equalsIgnoreCase("S") && !resposta.equalsIgnoreCase("N")) {
            System.out.print("Resposta inválida. Digite S ou N: ");
            resposta = console.lerTexto().trim();
        }

        return resposta.equalsIgnoreCase("S");
    }
}