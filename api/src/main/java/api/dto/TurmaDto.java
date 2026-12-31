package api.dto;

import java.util.List;
import model.Turma;

public record TurmaDto(String id, String nome, String tipo, List<Pessoa> catequistas) {

    public record Pessoa(String id, String nome) {
    }

    public static TurmaDto de(Turma t) {
        return new TurmaDto(t.getIdTurma(), t.getNome(), t.getTipoTurma().name(),
                t.getCatequistas().stream().map(c -> new Pessoa(c.getId(), c.getNome())).toList());
    }
}
