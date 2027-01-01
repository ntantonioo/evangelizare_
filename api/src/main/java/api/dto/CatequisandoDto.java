package api.dto;

import java.util.List;
import model.Catequisando;
import model.Usuario;

public record CatequisandoDto(
        String id, String nome, String telefone, int idade,
        String turmaId, String turmaNome, List<ResponsavelResumo> responsaveis,
        java.time.LocalDate dataNascimento) {

    public record ResponsavelResumo(String id, String nome, String telefone, String parentesco) {
    }

    // Administrador e catequista veem os responsáveis; o responsável vê só o próprio vínculo;
    // o catequisando não recebe nenhum.
    public static CatequisandoDto de(Catequisando c, Usuario operador) {
        var turma = c.getTurma();
        var responsaveis = c.getVinculos().stream()
                .filter(v -> !(operador instanceof model.Catequisando)
                        && (!(operador instanceof model.Responsavel)
                        || v.getResponsavel().getId().equals(operador.getId())))
                .map(v -> new ResponsavelResumo(v.getResponsavel().getId(),
                        v.getResponsavel().getNome(), v.getResponsavel().getTelefone(),
                        v.getParentesco()))
                .toList();
        return new CatequisandoDto(c.getId(), c.getNome(), c.getTelefone(), c.getIdade(),
                turma == null ? null : turma.getIdTurma(),
                turma == null ? null : turma.getNome(),
                responsaveis, c.getDataNascimento());
    }
}
