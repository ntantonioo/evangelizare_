package api.web;

import api.seguranca.SessaoDoUsuario;
import exception.NoticiaNaoEncontradaException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import model.Noticia;
import model.Responsavel;
import service.responsavel.ResponsavelService;
import model.TipoNoticia;
import model.Turma;
import model.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import security.GeradorDeCredenciais;
import service.SistemaEvangelizare;

@RestController
@RequestMapping("/api/noticias")
public class ControladorDeNoticias {

    public record Dados(String titulo, String conteudo, TipoNoticia tipo, String turmaId) {
    }

    public record NoticiaDto(String id, String titulo, String conteudo, String tipo,
                             LocalDateTime dataPublicacao, String autor, String turma) {

        static NoticiaDto de(Noticia n) {
            return new NoticiaDto(n.getIdNoticia(), n.getTitulo(), n.getConteudo(),
                    n.getTipoNoticia().name(), n.getDataPublicacao(),
                    n.getAutor() == null ? null : n.getAutor().getNome(),
                    n.getTurma() == null ? null : n.getTurma().getNome());
        }
    }

    private final SistemaEvangelizare sistema;

    private final ResponsavelService filhos;

    public ControladorDeNoticias(SistemaEvangelizare sistema, ResponsavelService filhos) {
        this.sistema = sistema;
        this.filhos = filhos;
    }

    // Da mais recente para a mais antiga.
    @GetMapping
    public List<NoticiaDto> listar(HttpServletRequest pedido) {
        try {
            Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
            // o responsável recebe também as notícias das turmas dos filhos
            List<Noticia> noticias = operador instanceof Responsavel responsavel
                    ? filhos.pesquisarNoticiasDosFilhos(responsavel)
                    : sistema.pesquisarNoticiasDisponiveisPara(operador);
            return noticias.stream()
                    .sorted(Comparator.comparing(Noticia::getDataPublicacao).reversed())
                    .map(NoticiaDto::de)
                    .toList();
        } catch (NoticiaNaoEncontradaException semNoticias) {
            return List.of();
        }
    }

    @GetMapping("/{id}")
    public NoticiaDto consultar(@PathVariable String id, HttpServletRequest pedido)
            throws Exception {
        return NoticiaDto.de(
                sistema.pesquisarNoticiaPorId(id, SessaoDoUsuario.usuarioAtual(pedido)));
    }

    // Sem turmaId a notícia é geral (só administrador e coordenador).
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NoticiaDto publicar(@RequestBody Dados dados, HttpServletRequest pedido)
            throws Exception {
        Usuario operador = SessaoDoUsuario.usuarioAtual(pedido);
        Limites.conferir(dados.titulo(), dados.conteudo());
        Turma turma = dados.turmaId() == null
                ? null : sistema.pesquisarTurmaPorId(dados.turmaId(), operador).get(0);
        Noticia noticia = new Noticia(GeradorDeCredenciais.novoId(),
                dados.titulo(), dados.conteudo(), dados.tipo(), operador, turma);
        sistema.cadastrarNoticia(noticia, operador);
        return NoticiaDto.de(noticia);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable String id, HttpServletRequest pedido) throws Exception {
        sistema.removerNoticia(id, SessaoDoUsuario.usuarioAtual(pedido));
    }
}
