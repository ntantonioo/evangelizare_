package ui.telas;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import exception.CatequistaNaoEncontradoException;
import exception.NoticiaNaoEncontradaException;
import exception.TurmaNaoEncontradaException;

import model.*;
import security.GeradorDeCredenciais;
import ui.Console;
import service.SistemaEvangelizare;

public class TelaNoticia {

    private final SistemaEvangelizare sistema;
    private final Console console;
    private final Seletor seletor;

    public TelaNoticia(SistemaEvangelizare sistema, Console console) {
        this.sistema = sistema;
        this.console = console;
        this.seletor = new Seletor(console);
    }

    // MENU NOTICIAS

    public void menu(Usuario usuarioLogado) {
        int opcao;

        do {
            System.out.println("\n========== MENU DE NOTÍCIAS ==========");

            if (usuarioLogado.ehAdministrador()) {
                System.out.println("1 - Cadastrar notícia");
                System.out.println("2 - Consultar notícias");
                System.out.println("3 - Remover notícia");

            } else if (usuarioLogado instanceof Catequista) {
                System.out.println("1 - Cadastrar notícia");
                System.out.println("2 - Consultar notícias");

            } else if (usuarioLogado instanceof Catequisando) {
                System.out.println("1 - Consultar notícias");
            }

            System.out.println("0 - Voltar");
            System.out.print("Escolha uma opção: ");

            opcao = console.lerInt();

            switch (opcao) {
                case 1:
                    if (usuarioLogado.ehAdministrador()
                            || usuarioLogado instanceof Catequista) {
                        cadastrar(usuarioLogado);

                    } else if (usuarioLogado instanceof Catequisando) {
                        consultar(usuarioLogado);
                    }
                    break;

                case 2:
                    if (usuarioLogado.ehAdministrador()
                            || usuarioLogado instanceof Catequista) {
                        consultar(usuarioLogado);
                    } else {
                        System.out.println("Opção inválida.");
                    }
                    break;

                case 3:
                    if (usuarioLogado.ehAdministrador()) {
                        remover(usuarioLogado);
                    } else {
                        System.out.println("Opção inválida.");
                    }
                    break;

                case 0:
                    System.out.println("Retornando ao menu anterior...");
                    break;

                default:
                    System.out.println("Opção inválida.");
            }

        } while (opcao != 0);
    }

    private void consultar(Usuario usuarioLogado) {
        System.out.println("\n========== NOTÍCIAS ==========");

        List<Noticia> noticias = todasAsNoticias(usuarioLogado);

        if (noticias.isEmpty()) {
            System.out.println("Nenhuma notícia cadastrada.");
            return;
        }

        for (Noticia noticia : noticias) {
            System.out.println("\nTítulo: " + noticia.getTitulo());
            System.out.println("Tipo: " + noticia.getTipoNoticia());
            System.out.println("Conteúdo: " + noticia.getConteudo());
            System.out.println("Data: " + noticia.getDataPublicacao());
            System.out.println(
                    "Para: " + (noticia.getTurma() == null
                            ? "toda a comunidade"
                            : "turma " + noticia.getTurma().getNome())
            );
            System.out.println("Autor: " + noticia.getAutor().getNome());
        }
    }

    private void cadastrar(Usuario usuarioLogado) {
        System.out.println("\n========== CADASTRO DE NOTÍCIA ==========");

        // o ID e interno: o sistema gera
        String id = GeradorDeCredenciais.novoId();

        System.out.print("Título: ");
        String titulo = console.lerTexto();

        System.out.print("Conteúdo: ");
        String conteudo = console.lerTexto();

        // Escolher a categoria da notícia
        System.out.println("\nCategorias disponíveis:");

        TipoNoticia[] categorias = TipoNoticia.values();

        for (int i = 0; i < categorias.length; i++) {
            System.out.println((i + 1) + " - " + categorias[i]);
        }

        System.out.print("Escolha a categoria: ");
        int opcaoCategoria = console.lerInt();

        if (opcaoCategoria < 1 || opcaoCategoria > categorias.length) {
            System.out.println("Categoria inválida.");
            return;
        }

        TipoNoticia tipoNoticia = categorias[opcaoCategoria - 1];

        Turma turmaSelecionada = null;

        try {
            // O administrador escolhe se a notícia será geral ou específica.
            if (usuarioLogado.ehAdministrador()) {
                System.out.println("\n1 - Notícia geral");
                System.out.println("2 - Notícia para uma turma específica");
                System.out.print("Escolha uma opção: ");

                int opcaoTurma = console.lerInt();

                if (opcaoTurma == 1) {
                    turmaSelecionada = null;

                } else if (opcaoTurma == 2) {
                    turmaSelecionada = seletor.escolherTurma(sistema, "Turma da notícia", usuarioLogado);

                    if (turmaSelecionada == null) {
                        System.out.println("Cadastro cancelado.");
                        return;
                    }

                } else {
                    System.out.println("Opção inválida.");
                    return;
                }

                // O catequista só pode escolher uma de suas próprias turmas.
            } else if (usuarioLogado instanceof Catequista catequista) {
                List<Turma> turmas =
                        sistema.pesquisarTurmaPorCatequista(catequista.getId(), usuarioLogado);

                if (turmas.isEmpty()) {
                    System.out.println(
                            "Você não possui turmas cadastradas."
                    );
                    return;
                }

                turmaSelecionada = seletor.escolher("Suas turmas", turmas, Seletor::descricaoDaTurma);

                if (turmaSelecionada == null) {
                    System.out.println("Cadastro cancelado.");
                    return;
                }

            } else {
                System.out.println(
                        "Você não tem permissão para cadastrar notícias."
                );
                return;
            }

            Noticia noticia = new Noticia(
                    id,
                    titulo,
                    conteudo,
                    tipoNoticia,
                    usuarioLogado,
                    turmaSelecionada
            );

            sistema.cadastrarNoticia(noticia, usuarioLogado);

            System.out.println("\nNotícia cadastrada com sucesso!");

        } catch (CatequistaNaoEncontradoException
                 | TurmaNaoEncontradaException e) {

            System.out.println("Erro ao localizar os dados: " + e.getMessage());

        } catch (IllegalArgumentException e) {
            System.out.println("Não foi possível cadastrar: " + e.getMessage());
        }
    }

    private void remover(Usuario usuarioLogado) {
        System.out.println("\n========== REMOVER NOTÍCIA ==========");

        // Proteção adicional na interface.
        if (!usuarioLogado.ehAdministrador()) {
            System.out.println(
                    "Somente o administrador pode remover notícias."
            );
            return;
        }

        try {
            // escolhe da lista (do mais recente para o mais antigo)
            Noticia noticia = seletor.escolher(
                    "Notícia que deseja remover",
                    todasAsNoticias(usuarioLogado),
                    TelaNoticia::descricao
            );

            if (noticia == null) {
                System.out.println("Remoção cancelada.");
                return;
            }

            System.out.println("\nNotícia selecionada:");
            System.out.println(descricao(noticia));

            System.out.print("Confirma a remoção? (S/N): ");
            String confirmacao = console.lerTexto();

            if (confirmacao.equalsIgnoreCase("S")) {
                sistema.removerNoticia(noticia.getIdNoticia(), usuarioLogado);

                System.out.println("Notícia removida com sucesso!");
            } else {
                System.out.println("Remoção cancelada.");
            }

        } catch (NoticiaNaoEncontradaException e) {
            System.out.println("Não foi possível remover: " + e.getMessage());

        } catch (IllegalArgumentException e) {
            System.out.println("Operação não permitida: " + e.getMessage());
        }
    }

    // as noticias que o usuario pode ver, da mais recente para a mais antiga
    private List<Noticia> todasAsNoticias(Usuario usuario) {
        List<Noticia> todas = new ArrayList<>();

        for (TipoNoticia tipo : TipoNoticia.values()) {
            try {
                todas.addAll(sistema.pesquisarNoticiaPorTipo(tipo, usuario));
            } catch (NoticiaNaoEncontradaException e) {
                // nao ha noticias deste tipo
            }
        }

        todas.sort(Comparator.comparing(Noticia::getDataPublicacao).reversed());

        return todas;
    }

    private static String descricao(Noticia noticia) {
        String para = noticia.getTurma() == null
                ? "toda a comunidade"
                : "turma " + noticia.getTurma().getNome();

        return noticia.getTitulo() + " | " + noticia.getTipoNoticia() + " | " + para
                + " | " + Console.formatarData(noticia.getDataPublicacao().toLocalDate());
    }

    // CONSULTAR NOTICIAS

    public void consultarDisponiveis(Catequisando catequisando) {
        System.out.println("\n========== NOTÍCIAS ==========");

        try {
            List<Noticia> noticiasDisponiveis =
                    sistema.pesquisarNoticiasDisponiveisPara(catequisando);

            for (Noticia noticia : noticiasDisponiveis) {
                System.out.println("\nTítulo: " + noticia.getTitulo());
                System.out.println("Tipo: " + noticia.getTipoNoticia());
                System.out.println("Conteúdo: " + noticia.getConteudo());
                System.out.println("Data: " + noticia.getDataPublicacao());

                System.out.println(
                        "Autor: " + (noticia.getAutor() != null
                                ? noticia.getAutor().getNome()
                                : "Não informado")
                );

                System.out.println("--------------------------------");
            }

        } catch (NoticiaNaoEncontradaException e) {
            System.out.println(e.getMessage());
        }
    }
}