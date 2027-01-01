package api.web;

import java.time.LocalDate;
import java.time.Period;
import model.Usuario;

final class Nascimento {

    private Nascimento() {
    }

    // A data, quando enviada, manda na idade.
    static int idade(LocalDate data, Integer informada) {
        if (data == null) {
            if (informada == null) {
                throw new IllegalArgumentException("Informe a data de nascimento.");
            }
            return informada;
        }
        int anos = Period.between(data, LocalDate.now()).getYears();
        if (anos < 1 || anos > 120) {
            throw new IllegalArgumentException("Data de nascimento inválida.");
        }
        return anos;
    }

    static <T extends Usuario> T com(T usuario, LocalDate data) {
        usuario.setDataNascimento(data);
        return usuario;
    }

    interface Gravacao {
        void executar() throws Exception;
    }

    // A data entra junto na mesma gravação; se ela falhar, o valor anterior volta.
    static void atualizar(Usuario usuario, LocalDate data, Gravacao gravacao) throws Exception {
        LocalDate anterior = usuario.getDataNascimento();
        if (data != null) {
            usuario.setDataNascimento(data);
        }
        try {
            gravacao.executar();
        } catch (Exception erro) {
            usuario.setDataNascimento(anterior);
            throw erro;
        }
    }
}
