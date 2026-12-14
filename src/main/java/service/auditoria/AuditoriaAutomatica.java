package service.auditoria;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

import exception.AcessoNegadoException;
import model.AcaoAuditada;
import model.Noticia;
import model.ResultadoAuditoria;
import model.Turma;
import model.Usuario;

public class AuditoriaAutomatica {

    private final AuditoriaServiceMap auditoria;
    private final List<DescreveAlvos> fontes;

    public AuditoriaAutomatica(AuditoriaServiceMap auditoria, DescreveAlvos... fontes) {
        if (auditoria == null) {
            throw new IllegalArgumentException("O registro de ações é obrigatório.");
        }

        this.auditoria = auditoria;
        this.fontes = List.of(fontes);
    }

    public <T> T envolver(Class<T> tipoDoServico, T servico) {
        InvocationHandler tratador = (proxy, metodo, argumentos) -> {
            // equals, hashCode e toString não são operações do serviço.
            if (metodo.getDeclaringClass() == Object.class) {
                return metodo.invoke(servico, argumentos);
            }

            // O alvo é descrito ANTES da operação: depois de uma remoção, o ID não
            // aponta mais para ninguém e o nome se perderia.
            Ocorrencia ocorrencia = descrever(metodo, argumentos);

            Object resultado;

            try {
                resultado = metodo.invoke(servico, argumentos);
            } catch (InvocationTargetException e) {
                if (ocorrencia != null && e.getCause() instanceof AcessoNegadoException) {
                    ocorrencia.registrar(ResultadoAuditoria.NEGADO);
                }

                throw e.getCause(); // a exceção original do serviço, sem embrulho
            }

            if (ocorrencia != null) {
                ocorrencia.registrar(ResultadoAuditoria.SUCESSO);
            }

            return resultado;
        };

        return tipoDoServico.cast(Proxy.newProxyInstance(
                tipoDoServico.getClassLoader(), new Class<?>[]{tipoDoServico}, tratador));
    }

    // ---------- o que cada operação significa no registro ----------

    private Ocorrencia descrever(Method metodo, Object[] a) {
        if (a == null) {
            return null;
        }

        Usuario operador = ultimoUsuario(a);

        return switch (metodo.getName()) {
            case "cadastrarAdministradorInicial" ->
                    porObjeto(AcaoAuditada.CADASTRAR_ADMINISTRADOR_INICIAL, "ADMINISTRADOR",
                            a[0], a[0] instanceof Usuario novo ? novo : null, null);

            case "cadastrarAdministrador" ->
                    porObjeto(AcaoAuditada.CADASTRAR_ADMINISTRADOR, "ADMINISTRADOR", a[0], operador, null);

            case "cadastrarCatequista" ->
                    porObjeto(AcaoAuditada.CADASTRAR_CATEQUISTA, "CATEQUISTA", a[0], operador, null);
            case "atualizarCatequista" ->
                    porId(AcaoAuditada.ATUALIZAR_CATEQUISTA, "CATEQUISTA", a[0], operador, null);
            case "removerCatequista" ->
                    porId(AcaoAuditada.REMOVER_CATEQUISTA, "CATEQUISTA", a[0], operador, null);
            case "transferirCatequista" ->
                    porId(AcaoAuditada.TRANSFERIR_CATEQUISTA, "CATEQUISTA", a[0], operador,
                            "turma de destino: " + a[1]);
            case "definirCoordenador" ->
                    porId(AcaoAuditada.DEFINIR_COORDENADOR, "CATEQUISTA", a[0], operador,
                            Boolean.TRUE.equals(a[1]) ? "passou a coordenador" : "deixou de ser coordenador");

            case "cadastrarCatequisando" ->
                    porObjeto(AcaoAuditada.CADASTRAR_CATEQUISANDO, "CATEQUISANDO", a[0], operador, null);
            case "atualizarCatequisando" ->
                    porId(AcaoAuditada.ATUALIZAR_CATEQUISANDO, "CATEQUISANDO", a[0], operador, null);
            case "removerCatequisando" ->
                    porId(AcaoAuditada.REMOVER_CATEQUISANDO, "CATEQUISANDO", a[0], operador, null);
            case "transferirCatequisando" ->
                    porId(AcaoAuditada.TRANSFERIR_CATEQUISANDO, "CATEQUISANDO", a[0], operador,
                            "turma de destino: " + a[1]);

            case "cadastrarTurma" ->
                    porObjeto(AcaoAuditada.CADASTRAR_TURMA, "TURMA", a[0], operador, null);
            case "editarTurma" ->
                    porObjeto(AcaoAuditada.EDITAR_TURMA, "TURMA", a[0], operador, null);
            case "removerTurma" ->
                    porId(AcaoAuditada.REMOVER_TURMA, "TURMA", a[0], operador, null);

            // a[1] é o código de acesso: não é lido em lugar nenhum daqui
            case "redefinirSenha" ->
                    porId(AcaoAuditada.REDEFINIR_SENHA, "USUARIO", a[0], operador, null);

            // a pessoa que troca a senha é ela mesma o operador (a senha não é lida)
            case "alterarSenha" -> {
                String id = a[0] instanceof String s ? s : null;

                yield new Ocorrencia(
                        AcaoAuditada.ALTERAR_SENHA, id, nomeDe("USUARIO", id), perfilDeId(id),
                        "USUARIO", id, nomeDe("USUARIO", id), null);
            }

            case "cadastrarNoticia" ->
                    porObjeto(AcaoAuditada.CADASTRAR_NOTICIA, "NOTICIA", a[0], operador, null);
            case "removerNoticia" ->
                    porId(AcaoAuditada.REMOVER_NOTICIA, "NOTICIA", a[0], operador, null);

            // cadastrarAtividade(id, TÍTULO, ...): o título já vem nos argumentos
            case "cadastrarAtividade" ->
                    new Ocorrencia(AcaoAuditada.CADASTRAR_ATIVIDADE,
                            idDe(operador), nomeDe(operador), perfilDe(operador),
                            "ATIVIDADE", a[0] instanceof String s ? s : null,
                            a[1] instanceof String t ? t : null, null);
            case "atualizarAtividade" ->
                    porId(AcaoAuditada.ATUALIZAR_ATIVIDADE, "ATIVIDADE", a[0], operador, null);
            case "removerAtividade" ->
                    porId(AcaoAuditada.REMOVER_ATIVIDADE, "ATIVIDADE", a[0], operador, null);

            default -> null; // consultas e o que não é operação registrada
        };
    }

    private Ocorrencia porId(AcaoAuditada acao, String tipoAlvo, Object id, Usuario operador, String detalhe) {
        String idAlvo = id instanceof String s ? s : null;

        return new Ocorrencia(
                acao, idDe(operador), nomeDe(operador), perfilDe(operador),
                tipoAlvo, idAlvo, nomeDe(tipoAlvo, idAlvo), detalhe);
    }

    private Ocorrencia porObjeto(AcaoAuditada acao, String tipoAlvo, Object alvo, Usuario operador, String detalhe) {
        return new Ocorrencia(
                acao, idDe(operador), nomeDe(operador), perfilDe(operador),
                tipoAlvo, idDoObjeto(alvo), nomeDoObjeto(alvo), detalhe);
    }

    // ---------- identificação das pessoas e das coisas ----------

    // Nas operações que têm operador, ele é sempre o ÚLTIMO argumento. Olhar só essa posição
    // importa: com operador nulo, procurar "o último usuário" escolheria o usuário que está
    // sendo cadastrado, e o registro apontaria a pessoa errada como autora.
    private static Usuario ultimoUsuario(Object[] a) {
        return a.length > 0 && a[a.length - 1] instanceof Usuario usuario ? usuario : null;
    }

    private static String idDe(Usuario usuario) {
        return usuario == null ? null : usuario.getId();
    }

    private static String nomeDe(Usuario usuario) {
        return usuario == null ? null : usuario.getNome();
    }

    private static String perfilDe(Usuario usuario) {
        return DescreveAlvos.perfilDe(usuario);
    }

    private String perfilDeId(String idUsuario) {
        for (DescreveAlvos fonte : fontes) {
            String perfil = fonte.descreverPerfil(idUsuario);

            if (perfil != null) {
                return perfil;
            }
        }

        return "DESCONHECIDO";
    }

    private String nomeDe(String tipoAlvo, String id) {
        if (id == null) {
            return null;
        }

        for (DescreveAlvos fonte : fontes) {
            String nome = fonte.descreverAlvo(tipoAlvo, id);

            if (nome != null) {
                return nome;
            }
        }

        return null;
    }

    private static String idDoObjeto(Object alvo) {
        if (alvo instanceof Usuario usuario) {
            return usuario.getId();
        }

        if (alvo instanceof Turma turma) {
            return turma.getIdTurma();
        }

        if (alvo instanceof Noticia noticia) {
            return noticia.getIdNoticia();
        }

        return null;
    }

    private static String nomeDoObjeto(Object alvo) {
        if (alvo instanceof Usuario usuario) {
            return usuario.getNome();
        }

        if (alvo instanceof Turma turma) {
            return turma.getIdTurma() + " (" + turma.getTipoTurma() + ")";
        }

        if (alvo instanceof Noticia noticia) {
            return noticia.getTitulo();
        }

        return null;
    }

    // ---------- uma operação, já descrita, esperando o resultado ----------

    private final class Ocorrencia {

        private final AcaoAuditada acao;
        private final String idOperador;
        private final String nomeOperador;
        private final String perfilOperador;
        private final String tipoAlvo;
        private final String idAlvo;
        private final String nomeAlvo;
        private final String detalhe;

        private Ocorrencia(
                AcaoAuditada acao, String idOperador, String nomeOperador, String perfilOperador,
                String tipoAlvo, String idAlvo, String nomeAlvo, String detalhe) {

            this.acao = acao;
            this.idOperador = idOperador;
            this.nomeOperador = nomeOperador;
            this.perfilOperador = perfilOperador;
            this.tipoAlvo = tipoAlvo;
            this.idAlvo = idAlvo;
            this.nomeAlvo = nomeAlvo;
            this.detalhe = detalhe;
        }

        private void registrar(ResultadoAuditoria resultado) {
            auditoria.registrar(
                    idOperador, nomeOperador, perfilOperador,
                    acao, tipoAlvo, idAlvo, nomeAlvo, resultado, detalhe);
        }
    }
}