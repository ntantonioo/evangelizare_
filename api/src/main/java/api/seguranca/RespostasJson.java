package api.seguranca;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;

// Respostas de erro em JSON escritas pelos filtros (que rodam antes do Spring).
public final class RespostasJson {

    private RespostasJson() {
    }

    public static void erro(HttpServletResponse resposta, int status, String codigo, String mensagem)
            throws IOException {

        resposta.setStatus(status);
        resposta.setContentType("application/json");
        resposta.setCharacterEncoding("UTF-8");
        resposta.setHeader("Cache-Control", "no-store");
        resposta.getWriter().write(
                "{\"codigo\":" + texto(codigo) + ",\"mensagem\":" + texto(mensagem) + "}");
    }

    // um texto como string JSON, com aspas, barras e caracteres de controle escapados
    public static String texto(String valor) {
        if (valor == null) {
            return "null";
        }

        StringBuilder sb = new StringBuilder("\"");

        for (int i = 0; i < valor.length(); i++) {
            char c = valor.charAt(i);

            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }

        return sb.append('"').toString();
    }
}
