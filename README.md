# Evangelizare

**Sistema de apoio à catequese**

O Evangelizare organiza a catequese de uma paróquia: cadastros, turmas, frequência, notícias e atividades. Cada pessoa vê apenas o que o seu perfil permite. O sistema pode ser usado pelo site ou, para tarefas básicas, pelo terminal.

## Funcionalidades

- **Acesso:** login, código de primeiro acesso válido por 7 dias, troca obrigatória de senha, redefinição e desbloqueio.
- **Cadastros:** catequisandos, responsáveis, catequistas, administradores e turmas, com transferência e fila “aguardando turma”.
- **Frequência:** presença, falta e falta justificada por data, com totais. O responsável acompanha os filhos.
- **Comunicação:** notícias gerais ou por turma e atividades com prazo.
- **Perfil:** dados pessoais, turma, filhos (para o responsável) e foto, que só a própria pessoa coloca e vê.
- **Registro de ações:** quem fez o quê e quando, inclusive tentativas negadas.

## Perfis

| Perfil | O que faz |
|---|---|
| **Administrador** | Gerencia cadastros, turmas e notícias, consulta frequência e o registro de ações. |
| **Coordenador** | É um catequista com os mesmos poderes do administrador. |
| **Catequista** | Cuida dos catequisandos da própria turma, faz a chamada e publica atividades e notícias. |
| **Catequisando** | Consulta notícias, atividades, turma e a própria frequência. |
| **Responsável** | Acompanha os filhos: turma, atividades, notícias e faltas. |

Tipos de turma: Catequese Infantil, Crisma Jovem e Crisma Adulto. Na Catequese Infantil, o catequisando não tem acesso próprio.

## Tecnologias

Java 17, Maven, Spring Boot, SQLite, JUnit 5, HTML, CSS e JavaScript.

## Organização

| Módulo | Responsabilidade |
|---|---|
| `core` | Regras de negócio, permissões, auditoria, segurança de senhas e banco de dados. |
| `api` | Servidor web, sessão, filtros de segurança e o site (`src/main/resources/static`). |
| `terminal` | Interface de menus no terminal. |

## Como executar

É preciso ter Java 17 ou superior e Maven (o IntelliJ já inclui o Maven). Na raiz do projeto:

```bash
mvn package
```

### Primeiro administrador

Com o banco ainda vazio, o terminal cria o administrador (usuário `ADM001`) usando a variável `EVANGELIZARE_ADMIN_SENHA`. A senha precisa seguir a política do sistema. No Git Bash ou Linux:

```bash
read -rsp "Senha do administrador: " EVANGELIZARE_ADMIN_SENHA; echo
export EVANGELIZARE_ADMIN_SENHA
java -jar terminal/target/evangelizare-terminal-1.0.0-SNAPSHOT.jar
unset EVANGELIZARE_ADMIN_SENHA
```

Feche o terminal antes de ligar o site.

### Site

```bash
java -jar api/target/evangelizare-api-1.0.0-SNAPSHOT.jar
```

Acesse `http://localhost:8080`.

> **Atenção:** não rode o terminal e o servidor, ou dois servidores, sobre o mesmo banco ao mesmo tempo. Os dados ficam carregados na memória e um pode sobrescrever o outro.

## Dados

| Arquivo | Conteúdo |
|---|---|
| `dados/evangelizare.db` | Cadastros, turmas, publicações e registro de ações. |
| `dados/frequencia.db` | Chamadas. |
| `dados/fotos/` | Fotos de perfil. |

A pasta é relativa ao local de onde o programa é iniciado. Para mudar o lugar, defina `EVANGELIZARE_BANCO` com o caminho completo do arquivo `evangelizare.db`; os demais ficam ao lado dele.

A frequência e a data de nascimento são usadas pelo site. O terminal não faz chamada e ainda pede a idade.

## Publicação

1. Use o perfil de produção: `java -jar evangelizare-api.jar --spring.profiles.active=producao`.
2. Coloque o sistema atrás de um proxy com HTTPS (por exemplo, Nginx), repassando o cabeçalho `Host` original e os cabeçalhos `X-Forwarded-*`.
3. Bloqueie no firewall o acesso externo à porta 8080.
4. Faça backup diário da pasta de dados. Pare o serviço durante a cópia ou use o comando `.backup` do SQLite. Guarde uma cópia protegida fora do servidor e teste a restauração.

### Privacidade

O sistema guarda dados de crianças e adolescentes. Antes do uso real, a paróquia deve definir a autorização dos responsáveis, o aviso de privacidade, quem tem acesso e por quanto tempo os dados são mantidos (LGPD). Nunca envie a pasta `dados` ao GitHub.

## Testes

```bash
mvn test
```

O GitHub Actions compila e testa o projeto a cada envio para `main` e a cada pull request.

O teste de capacidade não faz parte do `mvn test`: rode o `main` de `api/src/test/java/CargaDoServidor.java` pelo IntelliJ. Ele usa um banco temporário com dados fictícios.

---

*Evangelizare: tecnologia a serviço da comunidade catequética.*
