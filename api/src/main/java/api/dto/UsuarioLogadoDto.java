package api.dto;

import model.Usuario;
import service.auditoria.DescreveAlvos;

// O que o site recebe sobre quem está entrado. Nunca inclui senha, hash, telefone nem login.
public record UsuarioLogadoDto(
        String id,
        String nome,
        String perfil,
        boolean administrador,
        boolean trocaDeSenhaObrigatoria) {

    public static UsuarioLogadoDto de(Usuario usuario) {
        return new UsuarioLogadoDto(
                usuario.getId(),
                usuario.getNome(),
                DescreveAlvos.perfilDe(usuario),
                usuario.ehAdministrador(),
                usuario.isSenhaProvisoria()
        );
    }
}
