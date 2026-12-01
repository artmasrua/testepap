# Banco de dados do PAP Online

Este resumo apresenta como o sistema modela e persiste os dados, de forma
adequada para explicar o banco durante a apresentação.

## Tecnologias

O acesso a dados é feito com **Spring Data JPA** e **Hibernate**:

- As classes de domínio anotadas com `@Entity` representam os dados persistidos.
- Interfaces `Repository` concentram consultas e operações de persistência.
- Os services aplicam regras de negócio antes de salvar ou consultar dados.
- O banco muda conforme o perfil: H2 localmente e nos testes; PostgreSQL no
  perfil de produção e no Docker Compose.

O Hibernate usa as configurações de cada perfil para validar ou sincronizar o
schema com as entidades. A aplicação não usa um único banco para todos os
ambientes.

## Entidades principais

As entidades cobrem as áreas centrais do sistema:

| Grupo | Exemplos de dados |
|---|---|
| Usuários | `Usuario`, `Aluno`, `Profissional` e `Administrador`: identidade, contato, senha protegida, perfil e estado da conta |
| Agenda | `Atendimento`, `HorarioDisponivel`, `AreaServico` e `DataBloqueada` |
| Apoio ao aluno | `SolicitacaoAdaptacao`, `Anexo` e `AnexoConteudo` |
| Comunicação | `Conversa`, `Mensagem`, `Notificacao` e `AvisoInstitucional` |
| Registros clínicos | `RegistroAtendimento` e `AuditoriaAtendimento` |
| Privacidade e administração | `RegistroAcessoDados`, `SolicitacaoLgpd`, `VinculoInstitucional` e `TokenRecuperacaoSenha` |
| Arquivos de perfil | `FotoPerfil` |

As entidades normalmente têm um identificador gerado pelo banco. O modelo
`Usuario` é a base comum das contas; aluno, profissional e administrador são
especializações. Muitas ligações entre registros são representadas por campos
de identificador, como `alunoId`, `profissionalId`, `conversaId` e `areaId`.
Os services usam esses IDs para validar propriedade e relacionamentos antes de
permitir operações.

Exemplo simplificado de um fluxo de agendamento:

```text
Aluno escolhe um HorarioDisponivel e uma AreaServico
        |
        v
Atendimento guarda os IDs do aluno, profissional, horário e área
        |
        v
O serviço valida disponibilidade e regras de negócio
        |
        v
Repository persiste o atendimento e atualiza o horário
```

## Dados sensíveis e proteção

- Senhas são armazenadas com hash BCrypt, não em texto simples.
- Os campos de conteúdo do prontuário são cifrados com AES-256-GCM pelo
  `CampoClinicoConverter` antes de serem persistidos.
- A chave clínica vem da variável `PAP_CLINICAL_KEY`. Ela é necessária para
  decifrar os registros; deve ser protegida e mantida em backup seguro.
- O backend restringe o prontuário ao profissional responsável pelo atendimento.
- Os DTOs controlam os dados expostos pela API, em vez de retornar entidades
  indiscriminadamente.
- A trilha de acesso a dados pessoais registra metadados de auditoria, sem
  guardar o conteúdo pessoal consultado.

Criptografia em repouso não substitui controle de acesso, proteção do banco,
segredos, backups e política de retenção.

## Bancos por ambiente

| Ambiente | Banco | Observação |
|---|---|---|
| `local` | H2 em arquivo | Os dados ficam em `paponline/data/` entre execuções locais |
| `test` | H2 em memória | Banco isolado/recriado para os testes |
| `prod` | PostgreSQL | Conexão configurada por variáveis de ambiente |
| Docker Compose | PostgreSQL 16 | Container local com volume persistente do Compose |
| Render | PostgreSQL provisionado à parte | O serviço da aplicação recebe a URL e as credenciais em variáveis seguras |

No Compose, o volume do PostgreSQL mantém os dados mesmo depois de encerrar os
containers. `docker compose down` preserva o volume; `docker compose down -v`
remove os volumes e os dados associados. No Render, o banco é um serviço
separado da aplicação e deve ter backups e retenção configurados.

## Caminho de leitura e gravação

```text
Controller
    -> Service valida identidade, permissões e regras
        -> Repository consulta ou grava entidades JPA
            -> Hibernate executa SQL no banco configurado
```

Essa organização evita que controllers precisem escrever SQL diretamente e
permite manter validações de domínio nos services. Transações são usadas em
operações que precisam manter alterações relacionadas consistentes, como
reservar um horário e criar o atendimento.

## O que dizer na apresentação

> “O banco é relacional e acessado por Spring Data JPA/Hibernate. As entidades
> representam usuários, atendimentos, horários, solicitações, mensagens e
> registros clínicos; os repositories fazem a persistência, enquanto os services
> validam as regras antes de gravar. Usamos H2 para desenvolvimento e testes e
> PostgreSQL no Docker e em produção. Senhas ficam protegidas por BCrypt e o
> conteúdo do prontuário é cifrado com AES-256-GCM.”

Se perguntarem sobre dados clínicos:

> “O conteúdo clínico é cifrado antes de ir para o banco e só o profissional
> responsável pode consultá-lo pela aplicação. A chave fica fora do código, em
> `PAP_CLINICAL_KEY`; perdê-la impede a leitura dos registros.”

## Limites para explicar com precisão

- O H2 usado em testes não substitui testes operacionais com PostgreSQL real.
- A configuração da conexão não configura automaticamente backups, retenção ou
  alta disponibilidade.
- O uso de entidades e criptografia não é, sozinho, prova de conformidade legal
  ou de segurança completa.
- A chave clínica precisa de gestão e backup seguros; não deve ser compartilhada
  nem commitada no repositório.

## Arquivos para consultar

- `paponline/src/main/java/com/br/unifor/paponline/entidades/` — entidades JPA.
- `paponline/src/main/java/com/br/unifor/paponline/repository/` — interfaces de
  persistência.
- `paponline/src/main/java/com/br/unifor/paponline/service/` — regras que usam
  os repositories.
- `paponline/src/main/java/com/br/unifor/paponline/entidades/RegistroAtendimento.java`
  e `CampoClinicoConverter.java` — cifragem dos campos clínicos.
- `paponline/src/main/resources/application-local.yaml`,
  `application-test.yaml` e `application-prod.yaml` — configuração dos bancos
  por ambiente.
