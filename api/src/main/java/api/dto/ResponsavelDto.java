package api.dto;

import model.Responsavel;

// Quem pode ver um responsável é decidido pelo serviço.
public record ResponsavelDto(String id, String nome, String telefone) {

    public static ResponsavelDto de(Responsavel r) {
        return new ResponsavelDto(r.getId(), r.getNome(), r.getTelefone());
    }
}
