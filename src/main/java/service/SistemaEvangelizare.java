package service;

import java.util.List;

import exception.CatequisandoNaoEncontradoException;
import exception.CatequistaNaoEncontradoException;
import exception.TurmaNaoEncontradaException;
import exception.NoticiaNaoEncontradaException;
import exception.ResponsavelNaoEncontradoException;

import model.Noticia;
import model.TipoNoticia;
import model.Administrador;
import model.Catequisando;
import model.Catequista;
import model.Turma;
import model.Usuario;
import model.Responsavel;
import model.ResumoDaTurma;
import model.VinculoResponsavel;

public interface SistemaEvangelizare {

    // Operações que alteram dados recebem o "operador": o usuário que as pediu.
    // O serviço confere a permissão dele (AcessoNegadoException se não puder).
    // Administrador e coordenador contam como administrador (ehAdministrador()).

    // Consultas (pesquisar...) também recebem o "operador" e só devolvem o que ele pode ver:
    //  - por ID: AcessoNegadoException se ele não puder ver (para quem não é administrador,
    //    "não existe" e "não pode ver" têm a mesma resposta, para não revelar o que existe);
    //  - por nome, por turma etc.: a lista vem só com o que ele pode ver.
    // Ficam sem operador, por acontecerem antes do login: autenticarUsuario,
    // pesquisarUsuarioPorLogin e existeAdministrador.

    // Usuários e autenticação

    void cadastrarAdministrador(Administrador administrador, Usuario operador);

    Usuario pesquisarUsuarioPorId(String id, Usuario operador);

    boolean autenticarUsuario(String login, String senha);

    Usuario pesquisarUsuarioPorLogin(String login);

    List<Usuario> pesquisarUsuarioPorNome(String nome, Usuario operador);

    List<Responsavel> pesquisarResponsavelPorNome(String nome, Usuario operador);

    String sugerirLogin(String nome);

    boolean existeAdministrador();

    // Verificações que não entregam dados de ninguém. Servem aos outros serviços e à
    // camada de sessão da API, que precisam saber se algo existe sem ter um operador.

    /** O usuário informado é exatamente o objeto cadastrado no sistema (e não uma cópia). */
    boolean existeUsuarioCadastrado(Usuario usuario);

    boolean existeUsuario(String id);

    boolean existeTurma(String idTurma);

    void cadastrarAdministradorInicial(Administrador administrador);

    void alterarSenha(String idUsuario, String senhaAtual, String novaSenha);

    void redefinirSenha(String idUsuario, String senhaProvisoria, Usuario administradorLogado);

    // Catequista

    void cadastrarCatequista(Catequista catequista, Usuario operador);

    void removerCatequista(String id, Usuario operador)
            throws CatequistaNaoEncontradoException;

    Catequista pesquisarCatequistaPorId(String id, Usuario operador)
            throws CatequistaNaoEncontradoException;

    List<Catequista> pesquisarCatequistaPorNome(String nome, Usuario operador);

    void atualizarCatequista(String id, String telefone, int idade, String anoDeIngresso,
                             Usuario operador)
            throws CatequistaNaoEncontradoException;

    void transferirCatequista(
            String idCatequista,
            String idNovaTurma,
            Usuario operador
    ) throws CatequistaNaoEncontradoException,
            TurmaNaoEncontradaException;

    // Catequisando

    void cadastrarCatequisando(Catequisando catequisando, Usuario operador)
            throws TurmaNaoEncontradaException;

    void atualizarCatequisando(String id, String telefone, int idade,
                               List<VinculoResponsavel> vinculos, Usuario operador)
            throws CatequisandoNaoEncontradoException;

    void removerCatequisando(String id, Usuario operador)
            throws CatequisandoNaoEncontradoException;

    Catequisando pesquisarCatequisandoPorId(String id, Usuario operador)
            throws CatequisandoNaoEncontradoException;

    List<Catequisando> pesquisarCatequisandoPorNome(String nome, Usuario operador);

    List<Catequisando> pesquisarCatequisandosPorTurma(String idTurma, Usuario operador);

    /** Catequisandos já registrados cuja turma ainda não foi definida. */
    List<Catequisando> pesquisarCatequisandosAguardandoTurma(Usuario operador);

    /** Muda a turma do catequisando; para quem aguarda turma, é a definição da turma. */
    void transferirCatequisando(String idCatequisando, String idNovaTurma, Usuario operador)
            throws CatequisandoNaoEncontradoException,
            TurmaNaoEncontradaException;

    // Responsável

    Responsavel pesquisarResponsavelPorId(String id, Usuario operador)
            throws ResponsavelNaoEncontradoException;

    List<Catequisando> pesquisarCatequisandosPorResponsavel(String idResponsavel, Usuario operador)
            throws ResponsavelNaoEncontradoException;

    // Coordenação e visão geral (administrador)

    void definirCoordenador(String idCatequista, boolean coordenador, Usuario administradorLogado)
            throws CatequistaNaoEncontradoException;

    /** A turma completa: catequistas, catequisandos e os responsáveis de cada um. */
    ResumoDaTurma resumirTurma(String idTurma, Usuario administradorLogado)
            throws TurmaNaoEncontradaException;

    // Turma

    void cadastrarTurma(Turma turma, Usuario operador)
            throws CatequistaNaoEncontradoException;

    void removerTurma(String idTurma, Usuario operador)
            throws TurmaNaoEncontradaException;

    void editarTurma(Turma turma, Usuario operador)
            throws TurmaNaoEncontradaException,
            CatequistaNaoEncontradoException;

    List<Turma> pesquisarTurmaPorId(String idTurma, Usuario operador)
            throws TurmaNaoEncontradaException;

    List<Turma> pesquisarTurmaPorTipo(String tipoTurma, Usuario operador)
            throws TurmaNaoEncontradaException;

    List<Turma> pesquisarTurmaPorCatequista(String catequistaId, Usuario operador)
            throws CatequistaNaoEncontradoException,
            TurmaNaoEncontradaException;

    List<Turma> pesquisarTurmaPorCatequisando(String catequisandoId, Usuario operador)
            throws CatequisandoNaoEncontradoException,
            TurmaNaoEncontradaException;

    // Noticias

    void cadastrarNoticia(Noticia noticia, Usuario usuarioLogado);

    void removerNoticia(String idNoticia, Usuario usuarioLogado)
            throws NoticiaNaoEncontradaException;

    Noticia pesquisarNoticiaPorId(String idNoticia, Usuario operador)
            throws NoticiaNaoEncontradaException;

    List<Noticia> pesquisarNoticiaPorTipo(TipoNoticia tipoNoticia, Usuario operador)
            throws NoticiaNaoEncontradaException;

    List<Noticia> pesquisarNoticiasDisponiveisPara(Usuario usuarioLogado)
            throws NoticiaNaoEncontradaException;
}