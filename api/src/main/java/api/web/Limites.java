package api.web;

// Tamanho máximo dos textos publicados pelo site.
final class Limites {

    private Limites() {
    }

    static void conferir(String titulo, String texto) {
        if ((titulo != null && titulo.length() > 150) || (texto != null && texto.length() > 5000)) {
            throw new IllegalArgumentException(
                    "O título aceita até 150 caracteres e o texto até 5000.");
        }
    }
}
