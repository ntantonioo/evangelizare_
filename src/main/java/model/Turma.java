package model;

import java.util.ArrayList;
import java.util.List;

public class Turma {

    // maximo de caracteres do nome da turma
    public static final int TAMANHO_MAXIMO_DO_NOME = 60;

    private String idTurma;
    // nome que o administrador escolhe (ex.: "Crisma Jovem 2026 - sabado"); o ID e so interno
    private String nome;
    private TipoTurma tipoTurma;
    private List<Catequista> catequistas;

    // sem nome informado, o nome e o proprio ID (turmas antigas, cujo ID era digitado)
    public Turma(
            String idTurma,
            TipoTurma tipoTurma,
            Catequista catequista) {

        this(idTurma, idTurma, tipoTurma, catequista);
    }

    public Turma(
            String idTurma,
            String nome,
            TipoTurma tipoTurma,
            Catequista catequista) {

        this.idTurma = idTurma;
        this.nome = nome == null ? null : nome.trim();
        this.tipoTurma = tipoTurma;
        this.catequistas = new ArrayList<>();

        if (catequista != null) {
            this.catequistas.add(catequista);
        }
    }

    public String getIdTurma() {
        return idTurma;
    }

    public void setIdTurma(String idTurma) {
        this.idTurma = idTurma;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException(
                    "O nome da turma é obrigatório."
            );
        }

        if (nome.trim().length() > TAMANHO_MAXIMO_DO_NOME) {
            throw new IllegalArgumentException(
                    "O nome da turma pode ter no máximo "
                            + TAMANHO_MAXIMO_DO_NOME + " caracteres."
            );
        }

        this.nome = nome.trim();
    }

    public TipoTurma getTipoTurma() {
        return tipoTurma;
    }

    public void setTipoTurma(TipoTurma tipoTurma) {
        this.tipoTurma = tipoTurma;
    }

    // Retorna o primeiro catequista, mantendo compatibilidade
    // com os trechos antigos do projeto.
    public Catequista getCatequista() {
        if (catequistas.isEmpty()) {
            return null;
        }

        return catequistas.get(0);
    }

    // Atualiza o primeiro catequista sem remover o segundo.
    public void setCatequista(Catequista catequista) {
        if (catequista == null) {
            throw new IllegalArgumentException(
                    "O catequista não pode ser nulo."
            );
        }

        if (catequistas.isEmpty()) {
            catequistas.add(catequista);
        } else {
            catequistas.set(0, catequista);
        }
    }

    // Retorna uma cópia da lista de catequistas.
    public List<Catequista> getCatequistas() {
        return new ArrayList<>(catequistas);
    }

    // Adiciona um segundo catequista, respeitando o limite de dois.
    public void adicionarCatequista(Catequista catequista) {
        if (catequista == null) {
            throw new IllegalArgumentException(
                    "O catequista não pode ser nulo."
            );
        }

        if (catequistas.size() >= 2) {
            throw new IllegalArgumentException(
                    "A turma já possui dois catequistas."
            );
        }

        for (Catequista existente : catequistas) {
            if (existente.getId().equals(catequista.getId())) {
                throw new IllegalArgumentException(
                        "Este catequista já está associado à turma."
                );
            }
        }

        catequistas.add(catequista);
    }

    public void atualizarCatequistas(List<Catequista> novosCatequistas) {
        if (novosCatequistas == null || novosCatequistas.isEmpty()) {
            throw new IllegalArgumentException(
                    "A turma precisa ter pelo menos um catequista"
            );
        }

        if (novosCatequistas.size() > 2) {
            throw new IllegalArgumentException(
                    "A turma pode ter no máximo dois catequistas."
            );
        }

        List<Catequista> listaValida = new ArrayList<>();

        for (Catequista catequista : novosCatequistas) {
            if (catequista == null || catequista.getId() == null) {
                throw new IllegalArgumentException(
                        "O catequista e seu ID são obrigatório."
                );
            }

            boolean duplicado = listaValida.stream()
                    .anyMatch(existente ->
                            existente.getId().equals(catequista.getId())
                    );

            if (duplicado) {
                throw new IllegalArgumentException(
                        "Este catequista já está associado à turma."
                );
            }

            listaValida.add(catequista);
        }

        this.catequistas.clear();
        this.catequistas.addAll(listaValida);
    }

    @Override
    public String toString() {
        List<String> nomes = new ArrayList<>();

        for (Catequista catequista : catequistas) {
            nomes.add(catequista.getNome());
        }

        return "Turma{" +
                "idTurma='" + idTurma + '\'' +
                ", nome='" + nome + '\'' +
                ", tipoTurma=" + tipoTurma +
                ", catequistas=" + nomes +
                '}';
    }
}