package persistencia;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import exception.AcessoNegadoException;
import service.SistemaEvangelizareMap;
import service.atividade.AtividadeServiceMap;
import service.auditoria.AuditoriaServiceMap;

public class PersistenciaAutomatica {

    private final RepositorioSqlite repositorio;
    private final SistemaEvangelizareMap sistema;
    private final AtividadeServiceMap atividades;
    private final AuditoriaServiceMap auditoria;
    private final Object trava = new Object();

    // O registro de ações é obrigatório: um banco com registro, aberto sem ele, apagaria as
    // linhas do registro na primeira gravação (o que não está na memória sai do banco).
    public PersistenciaAutomatica(
            RepositorioSqlite repositorio,
            SistemaEvangelizareMap sistema,
            AtividadeServiceMap atividades,
            AuditoriaServiceMap auditoria) {
        this.repositorio = repositorio;
        this.sistema = sistema;
        this.atividades = atividades;
        this.auditoria = auditoria;
    }

    public void carregar() {
        synchronized (trava) {
            Estado estado = repositorio.carregar();

            sistema.restaurar(estado.usuarios, estado.turmas, estado.noticias);
            atividades.restaurar(estado.atividades);
            auditoria.restaurar(estado.auditoria);
        }
    }

    public void sincronizar() {
        synchronized (trava) {
            // Publicações de turmas ou catequistas que não existem mais saem junto.
            sistema.descartarOrfaos();
            atividades.descartarOrfaos();

            repositorio.sincronizar(new Estado(
                    sistema.listarUsuarios(),
                    sistema.listarTurmas(),
                    sistema.listarNoticias(),
                    atividades.listarAtividades(),
                    auditoria.listarRegistros()));
        }
    }

    // Leitura rápida na mesma trava das operações, sem gravar nada.
    public <T> T comTrava(java.util.function.Supplier<T> leitura) {
        synchronized (trava) {
            return leitura.get();
        }
    }

    public <T> T envolver(Class<T> tipoDoServico, T servico) {
        InvocationHandler tratador = (proxy, metodo, argumentos) -> {
            // equals, hashCode e toString não são operações do serviço.
            if (metodo.getDeclaringClass() == Object.class) {
                return metodo.invoke(servico, argumentos);
            }

            synchronized (trava) {
                Object resultado;

                try {
                    resultado = metodo.invoke(servico, argumentos);
                } catch (InvocationTargetException e) {
                    // Uma operação negada por falta de permissão não muda nada, mas deixa
                    // uma linha no registro de ações: ela também precisa ir para o banco.
                    if (!somenteConsulta(metodo) && e.getCause() instanceof AcessoNegadoException) {
                        sincronizar();
                    }

                    throw e.getCause(); // a exceção original do serviço, sem embrulho
                }

                if (!somenteConsulta(metodo)) {
                    sincronizar();
                }

                return resultado;
            }
        };

        return tipoDoServico.cast(Proxy.newProxyInstance(
                tipoDoServico.getClassLoader(), new Class<?>[]{tipoDoServico}, tratador));
    }

    private static boolean somenteConsulta(Method metodo) {
        String nome = metodo.getName();

        return nome.startsWith("pesquisar")
                || nome.startsWith("existe")
                || nome.startsWith("autenticar")
                || nome.startsWith("resumir")
                || nome.startsWith("listar");
    }
}