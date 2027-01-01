package api.dto;

import model.Catequista;
import model.Usuario;

// Telefone e demais dados só para administrador, coordenador e o próprio catequista.
public record CatequistaDto(
        String id, String nome, String telefone, Integer idade,
        String anoDeIngresso, Boolean coordenador, java.time.LocalDate dataNascimento) {

    public static CatequistaDto de(Catequista c, Usuario operador) {
        if (!operador.ehAdministrador() && !operador.getId().equals(c.getId())) {
            return new CatequistaDto(c.getId(), c.getNome(), null, null, null, null, null);
        }
        return new CatequistaDto(c.getId(), c.getNome(), c.getTelefone(), c.getIdade(),
                c.getAnoDeIngresso(), c.isCoordenador(), c.getDataNascimento());
    }
}
