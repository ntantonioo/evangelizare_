package model;

/**
 * As operações que o registro de ações guarda. O nome da constante é o que vai para o
 * banco; a descrição é o texto que aparece nas telas
 */
public enum AcaoAuditada {

    CADASTRAR_ADMINISTRADOR_INICIAL("criou o primeiro administrador", "criar o primeiro administrador"),
    CADASTRAR_ADMINISTRADOR("cadastrou o administrador", "cadastrar o administrador"),

    CADASTRAR_CATEQUISTA("cadastrou o catequista", "cadastrar o catequista"),
    ATUALIZAR_CATEQUISTA("alterou o catequista", "alterar o catequista"),
    REMOVER_CATEQUISTA("removeu o catequista", "remover o catequista"),
    TRANSFERIR_CATEQUISTA("transferiu o catequista", "transferir o catequista"),
    DEFINIR_COORDENADOR("alterou a coordenação do catequista", "alterar a coordenação do catequista"),

    CADASTRAR_CATEQUISANDO("cadastrou o catequisando", "cadastrar o catequisando"),
    ATUALIZAR_CATEQUISANDO("alterou o catequisando", "alterar o catequisando"),
    REMOVER_CATEQUISANDO("removeu o catequisando", "remover o catequisando"),
    TRANSFERIR_CATEQUISANDO("definiu a turma do catequisando", "definir a turma do catequisando"),

    CADASTRAR_TURMA("cadastrou a turma", "cadastrar a turma"),
    EDITAR_TURMA("alterou a turma", "alterar a turma"),
    REMOVER_TURMA("removeu a turma", "remover a turma"),

    REDEFINIR_SENHA("gerou um novo código de acesso para", "gerar um novo código de acesso para"),
    ALTERAR_SENHA("alterou a própria senha", "alterar a própria senha"),

    LOGIN("entrou no sistema", "entrar no sistema"),
    LOGIN_FALHOU("errou a senha ao tentar entrar no sistema", "entrar no sistema com a senha errada"),
    LOGIN_BLOQUEADO("teve o acesso bloqueado por tentativas erradas", "entrar no sistema (acesso bloqueado)"),
    LOGOUT("saiu do sistema", "sair do sistema"),
    DESBLOQUEAR_ACESSO("desbloqueou o acesso de", "desbloquear o acesso de"),

    CADASTRAR_NOTICIA("publicou a notícia", "publicar a notícia"),
    REMOVER_NOTICIA("removeu a notícia", "remover a notícia"),

    CADASTRAR_ATIVIDADE("publicou a atividade", "publicar a atividade"),
    ATUALIZAR_ATIVIDADE("alterou a atividade", "alterar a atividade"),
    REMOVER_ATIVIDADE("removeu a atividade", "remover a atividade");

    private final String descricao;
    private final String pedido;

    AcaoAuditada(String descricao, String pedido) {
        this.descricao = descricao;
        this.pedido = pedido;
    }

    /** O que foi feito, no passado ("removeu o catequisando"). */
    public String getDescricao() {
        return descricao;
    }

    /** O que se tentou fazer, no infinitivo ("remover o catequisando"), para tentativas negadas. */
    public String getPedido() {
        return pedido;
    }
}