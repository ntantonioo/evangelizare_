package api.seguranca;

import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Defesa contra pedidos forjados por outros sites (CSRF): um pedido que ALTERA dados só é
// aceito se vier do próprio site. O cookie SameSite=Strict já impede o navegador de enviar a
// sessão em pedidos de outros sites; esta conferência é a segunda camada.
// Só lógica de texto: não depende de servidor nenhum.
public class VerificadorDeOrigem {

    private static final Set<String> METODOS_SEGUROS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    // Origin: http(s)://servidor[:porta], sem caminho e sem usuário. Outros esquemas
    // (javascript:, file:, extensões do navegador) não são origens de um site.
    private static final Pattern ORIGEM = Pattern.compile("^https?://([^/?#@\\s]+)$");

    // Referer: uma URL http(s) completa; o que importa é o servidor
    private static final Pattern REFERENCIA = Pattern.compile("^https?://([^/?#@\\s]+)([/?#].*)?$");

    // outras origens aceitas (por exemplo, o site publicado em outro endereço), já em minúsculas
    private final Set<String> origensExtras = new TreeSet<>();

    public VerificadorDeOrigem(Collection<String> origensPermitidasAlemDoProprioSite) {
        if (origensPermitidasAlemDoProprioSite != null) {
            for (String origem : origensPermitidasAlemDoProprioSite) {
                if (origem != null && !origem.isBlank()) {
                    origensExtras.add(origem.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
    }

    // servidorDoPedido: o cabeçalho Host do pedido (por exemplo "localhost:8080")
    public boolean permitido(
            String metodo,
            String origin,
            String referer,
            String secFetchSite,
            String servidorDoPedido) {

        if (metodo == null) {
            return false;
        }

        // consultas não alteram nada
        if (METODOS_SEGUROS.contains(metodo.toUpperCase(Locale.ROOT))) {
            return true;
        }

        // 1) o navegador sempre manda Origin em pedidos que alteram dados entre sites
        if (origin != null) {
            String normalizada = origin.trim().toLowerCase(Locale.ROOT);

            if (origensExtras.contains(normalizada)) {
                return true;
            }

            Matcher m = ORIGEM.matcher(normalizada);

            // "null" (páginas isoladas) e textos fora do formato não passam
            return m.matches() && mesmoServidor(m.group(1), servidorDoPedido);
        }

        // 2) sem Origin, o navegador diz de onde vem pelo Sec-Fetch-Site
        if (secFetchSite != null) {
            String valor = secFetchSite.trim().toLowerCase(Locale.ROOT);

            return valor.equals("same-origin") || valor.equals("none");
        }

        // 3) sem os dois, o Referer
        if (referer != null) {
            Matcher m = REFERENCIA.matcher(referer.trim().toLowerCase(Locale.ROOT));

            return m.matches() && mesmoServidor(m.group(1), servidorDoPedido);
        }

        // 4) nenhum dos três: não é um navegador (curl, outro programa). Um site malicioso só
        // consegue forjar pedidos pelo navegador do usuário, e o navegador sempre manda algum deles.
        return true;
    }

    private static boolean mesmoServidor(String servidorDaOrigem, String servidorDoPedido) {
        return servidorDoPedido != null
                && servidorDaOrigem.equalsIgnoreCase(servidorDoPedido.trim());
    }
}
