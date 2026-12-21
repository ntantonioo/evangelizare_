# Evangelizare 

**Sistema de Apoio à Catequese**

O **Evangelizare** é um projeto desenvolvido em Java com o objetivo de auxiliar na organização das atividades de catequese, facilitando o gerenciamento de usuários, turmas e notícias da comunidade catequética.

O sistema busca organizar as informações e definir permissões de acordo com o perfil de cada usuário, promovendo uma gestão mais simples e eficiente da catequese.

## 🎯 Objetivos

- Organizar os cadastros de catequistas e catequisandos.
- Gerenciar turmas de catequese.
- Controlar o acesso às funcionalidades conforme o perfil do usuário.
- Centralizar notícias e informações relevantes para a comunidade catequética.
- Aplicar conceitos de Programação Orientada a Objetos (POO) e boas práticas de desenvolvimento.

## ⚙️ Funcionalidades

- [x] Estrutura inicial do sistema.
- [x] Menu principal interativo no terminal.
- [x] Modelagem de usuários e turmas.
- [x] Definição dos perfis de usuário e das regras de acesso.
- [x] Estrutura para gerenciamento de turmas e usuários.
- [x] Estrutura para autenticação de usuários.
- [x] Finalizar e testar os fluxos de cadastro.
- [x] Implementar o gerenciamento completo de notícias.
- [x] Cadastro e gerenciamento de catequisandos pelos catequistas responsáveis
- [x] Controle de permissões para publicação, consulta e remoção de notícias
- [x] Visão geral da turma: tela do administrador com os catequistas, os catequisandos e os responsáveis de cada um, em uma turma ou em todas.
- [x] O administrador cadastra, consulta, edita, remove e transfere catequisandos de qualquer turma, e o menu do administrador foi organizado em submenus.
- [x] Criação de Hasher para segurança das senhas
- [x] Atividades: o catequista publica atividades para a sua turma, com título, descrição e prazo opcional; os catequisandos consultam; o administrador acompanha e remove.
- [x] Banco de dados SQLite: os dados são gravados automaticamente a cada alteração e continuam lá quando o programa é fechado e aberto de novo.
- [x] Escolha de pessoas por busca de nome em listas numeradas, sem digitar IDs.
- [x] IDs gerados pelo sistema para turmas, notícias e atividades: ninguém digita mais um ID. A turma tem um **nome** escolhido pelo administrador (texto livre, obrigatório, até 60 caracteres e sem repetir entre turmas, sem diferenciar maiúsculas), que aparece nas listas, nas telas e no registro de ações. Turmas, notícias e atividades são escolhidas em listas numeradas. As turmas que já existiam ficam com o ID antigo como nome (esquema do banco na versão 5), e o administrador pode trocar quando quiser.
- [x] Aguardando turma: o administrador registra a família antes de definir a turma (por exemplo, em um mutirão de cadastro). O catequisando fica "aguardando turma", sem acesso próprio e sem ver publicações de turma, e o responsável já recebe o seu código de acesso. As regras que dependem do tipo da turma (responsável obrigatório na Catequese Infantil e na Crisma Jovem, acesso próprio na Crisma Jovem e na Crisma Adulta) são conferidas quando a turma é definida, e nesse momento o código de primeiro acesso de quem passa a ter acesso próprio é gerado.
- [x] Permissões no serviço: cada operação que altera dados recebe o usuário que a pediu (o "operador"), e o próprio serviço confere se ele pode, sem depender das telas. Administrador e coordenador fazem tudo; o catequista só cadastra, altera e remove catequisandos da turma dele; catequisando e responsável não alteram dados. Quem não pode recebe `AcessoNegadoException` (que continua sendo uma `IllegalArgumentException`, para a API poder responder 403 em vez de 400). O primeiro administrador continua sendo criado por `cadastrarAdministradorInicial`, sem operador.
- [x] Permissões de leitura no serviço: as consultas (`pesquisar...`) também recebem o operador e só devolvem o que ele pode ver. Administrador e coordenador veem tudo; o catequista vê a própria turma, os catequisandos dela e os responsáveis deles; o catequisando vê só ele mesmo, a própria turma e os catequistas dela (não os colegas); o responsável vê os filhos, as turmas e os catequistas deles. Consulta por ID de algo que não pode ver (ou que não existe) dá `AcessoNegadoException`, com a mesma resposta nos dois casos; buscas por nome e por turma devolvem só o permitido. A lista de quem aguarda turma é só do administrador. Ficam sem operador, por acontecerem antes do login, `autenticarUsuario`, `pesquisarUsuarioPorLogin` e `existeAdministrador`, além de `existeUsuario`, `existeUsuarioCadastrado` e `existeTurma`, que só respondem sim ou não.
- [x] Registro de ações (auditoria): o sistema anota quem cadastrou, alterou, transferiu ou removeu o quê, e quando, e também as tentativas negadas por falta de permissão. Cada linha guarda o nome e o perfil de quem fez, a ação, o nome e o ID de quem ou do que foi afetado (o nome continua lá mesmo depois de a pessoa ser removida), o resultado e, quando serve, um detalhe curto, como a turma de destino. Nunca entram senhas, códigos de acesso, telefone, idade nem o conteúdo alterado. A linha é gravada no banco na mesma transação da operação. O administrador (e o coordenador) consulta em "Registro de ações", por nome ou ID e por período, do mais recente para o mais antigo. Consultas e erros de preenchimento não são anotados.
- [ ] Desenvolver uma interface gráfica.

> O projeto está em desenvolvimento. A lista de funcionalidades será atualizada conforme novas etapas forem concluídas.

## 👥 Perfis de usuário

O sistema contempla três perfis principais:

| Perfil | Permissões previstas |
|---|---|
| **Administrador** | Cadastrar catequistas, gerenciar turmas e publicar notícias. |
| **Catequista** | Cadastrar catequisandos e acompanhar as informações relacionadas à catequese. |
| **Catequisando** | Consultar informações e notícias disponibilizadas pelo sistema. |
| **Responsável** | Consultar as informações e andamento do catequisando que é responsável. |

## 📚 Tipos de turma

O sistema contempla diferentes modalidades de catequese:

- Catequese Infantil
- Crisma Jovem
- Crisma Adulto

## 🛠️ Tecnologias e conceitos

- **Java** — linguagem de programação.
- **Maven** — gerenciamento do projeto e das dependências.
- **JUnit 5** — testes automatizados.
- **JDBC e SQLite** — persistência dos dados em banco.
- **Programação Orientada a Objetos (POO)** — organização do sistema em classes, objetos, interfaces e enums.
- **Collections Framework** — gerenciamento de dados em coleções.
- **Tratamento de exceções** — identificação e tratamento de situações excepcionais.
- **Git e GitHub** — versionamento e gerenciamento do código-fonte.

## 🧪 Testes e integração contínua

Os testes automatizados ficam em `core/src/test/java` e `terminal/src/test/java` e usam JUnit 5. Para rodá-los:

```
mvn test
```

A cada envio para a branch `main` e a cada pull request, o GitHub Actions (`.github/workflows/ci.yml`) compila o projeto, roda todos os testes e gera o JAR executável. Se nenhum teste for encontrado, a execução falha de propósito: o Maven, sozinho, termina com sucesso nesse caso ("No tests to run"), e isso esconderia o problema.

`mvn test` na raiz roda os testes de todos os módulos. O JAR executável do terminal é gerado por `mvn package`, em `terminal/target/`.


## 🏗️ Organização do projeto

O código é organizado em módulos e pacotes de acordo com suas responsabilidades.

| Módulo | Responsabilidade |
|---|---|
| `core` | As regras, o banco e a montagem do sistema: `model` (entidades como usuários, turmas e notícias), `service` (regras de negócio e operações; `service.auditoria` registra as ações: a consulta é só do administrador, e o Proxy anota cada operação sem mexer nas regras), `exception` (exceções específicas, como registros não encontrados), `persistencia` (banco SQLite: esquema na versão 5, com migrações encadeadas, leitura, gravação das diferenças e gravação automática após cada alteração), `security` (hash e política de senhas) e `aplicacao` (a montagem do sistema). |
| `terminal` | A interface de terminal (`ui`), dividida em `ui.menus` e `ui.telas`. |

Essa separação busca facilitar a manutenção, a leitura e a evolução do código.

---

*Evangelizare — tecnologia a serviço da comunidade catequética.*
