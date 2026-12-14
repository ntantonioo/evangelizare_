package service.auditoria;

import model.Administrador;
import model.Catequisando;
import model.Catequista;
import model.Responsavel;
import model.Usuario;

public interface DescreveAlvos {

    /**
     * Nome (de pessoa), título (de notícia ou atividade) ou identificação (de turma).
     * Devolve nulo se este serviço não conhece aquele tipo ou aquele ID.
     */
    String descreverAlvo(String tipoAlvo, String id);

    /** Perfil de um usuário (ADMINISTRADOR, CATEQUISTA...), ou nulo se não conhece. */
    default String descreverPerfil(String idUsuario) {
        return null;
    }

    /** O perfil de um usuário, no texto usado no registro de ações. */
    static String perfilDe(Usuario usuario) {
        if (usuario instanceof Administrador) {
            return "ADMINISTRADOR";
        }

        if (usuario instanceof Catequista) {
            return usuario.ehAdministrador() ? "COORDENADOR" : "CATEQUISTA";
        }

        if (usuario instanceof Catequisando) {
            return "CATEQUISANDO";
        }

        if (usuario instanceof Responsavel) {
            return "RESPONSAVEL";
        }

        return "DESCONHECIDO";
    }
}