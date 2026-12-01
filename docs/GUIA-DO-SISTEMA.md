# Guia completo do PAP Online

Este guia explica o propósito, a arquitetura, as funcionalidades, os principais
fluxos, a segurança, os padrões de projeto, os testes e a execução do PAP Online.
Ele descreve o comportamento encontrado no código; não substitui a especificação
oficial nem representa uma certificação de segurança, privacidade ou desempenho.

## 1. O que é o PAP Online

O PAP Online é uma aplicação web do Programa de Apoio Psicopedagógico da
Universidade de Fortaleza. Seu objetivo é reunir em um só lugar as atividades
de alunos, profissionais e administradores: cadastro, vínculo institucional,
agendamento, comunicação, solicitações de adaptação, prontuários e gestão.

O sistema é um **monólito**: backend e frontend fazem parte da mesma aplicação
Spring Boot e são publicados juntos. Há integração opcional com Kafka para um
evento de cadastro, mas isso não transforma o produto em uma arquitetura de
microserviços.

Aplicação publicada: <https://pap-online.onrender.com/>.

## 2. Tecnologias e estrutura

### Tecnologias principais

- Java 21 e Spring Boot 4.1.
- Spring MVC para endpoints HTTP e páginas da aplicação.
- Spring Data JPA e Hibernate para persistência relacional.
- H2 para desenvolvimento local e testes; PostgreSQL no perfil `prod`.
- Gradle Wrapper para compilar, testar e empacotar.
- HTML, CSS e JavaScript estáticos servidos pelo próprio backend.
- Docker para empacotar a aplicação; Docker Compose para executar localmente
  aplicação, PostgreSQL e Kafka em conjunto.
- Spring AOP para auditoria seletiva de acesso a dados pessoais e medição de
  tempo de resposta.
- Apache Kafka opcional para o evento `aluno.cadastrado`.
- BCrypt para armazenar senhas; AES-256-GCM para cifrar o conteúdo clínico.

### Caminho de uma requisição

```text
Navegador ou cliente de API
        |
        v
Spring MVC / Controller
        |
        v
Service (regras de negócio e autorização de domínio)
        |
        v
Repository / Spring Data JPA
        |
        v
H2 ou PostgreSQL
```

O backend também entrega os arquivos de interface do navegador. As páginas usam
a mesma origem da API; não há um frontend separado que precise ser publicado em
outro serviço.

### Diretórios importantes

| Caminho | Responsabilidade |
|---|---|
| `paponline/src/main/java/.../controller` | Endpoints HTTP e tradução entre requisições e serviços |
| `paponline/src/main/java/.../service` | Regras de negócio, transações e coordenação de operações |
| `paponline/src/main/java/.../repository` | Consultas e persistência com Spring Data JPA |
| `paponline/src/main/java/.../entidades` | Entidades persistidas e conversores JPA |
| `paponline/src/main/java/.../dto` | Contratos de entrada e saída da API |
| `paponline/src/main/java/.../config` | Sessão, autorização, configuração e tratamento de exceções |
| `paponline/src/main/java/.../aop` | Aspectos de auditoria e desempenho |
| `paponline/src/main/java/.../mensageria` | Evento, produtor, consumidor, handler e configuração Kafka |
| `paponline/src/main/resources/static` | Páginas, CSS e JavaScript do navegador |
| `paponline/src/test` | Testes unitários e de integração |
| `docker-compose.yml` | Ambiente local completo: app, PostgreSQL e Kafka |
| `docs/` | Documentação técnica e explicações deste sistema |

## 3. Perfis de usuário e áreas da aplicação

Há três perfis principais. O backend aplica as permissões por rota e também
valida propriedade e relacionamento nos serviços; ocultar um botão na interface
não é considerado controle de acesso suficiente.

### Aluno

O aluno pode:

- criar a própria conta e aceitar o termo de consentimento;
- consultar e atualizar os próprios dados;
- publicar foto de perfil e alterar a senha;
- consultar horários disponíveis e agendar atendimento;
- consultar, cancelar ou remarcar seus atendimentos dentro das regras;
- acompanhar solicitações de adaptação e enviar anexos;
- trocar mensagens nas conversas de que participa;
- consultar e marcar como lidas as próprias notificações;
- exportar os próprios dados e registrar solicitações LGPD;
- usar as opções de aparência da interface, como modo noturno e paletas para
  daltonismo.

O aluno não pode consultar prontuários clínicos.

### Profissional

O profissional pode:

- consultar sua agenda e os atendimentos que lhe pertencem;
- publicar, bloquear, liberar e manter seus horários;
- consultar o histórico dos alunos com quem possui vínculo de atendimento;
- registrar prontuários dos atendimentos pelos quais é responsável;
- analisar solicitações de adaptação dentro da área ou atribuição autorizada;
- conversar com participantes autorizados e com a coordenação;
- consultar e atualizar suas informações e notificações.

O profissional não pode acessar prontuários de outro profissional.

### Administrador / coordenação

O administrador pode:

- administrar alunos e profissionais, inclusive suspender e reativar contas;
- gerenciar áreas de serviço, avisos, calendário acadêmico e notificações;
- consultar agendas e dados administrativos;
- importar ou reverificar dados de vínculo institucional;
- acompanhar solicitações LGPD e a trilha de acesso a dados pessoais;
- consultar relatórios agregados de gestão;
- comunicar-se com alunos e profissionais.

O perfil administrativo **não** recebe acesso ao conteúdo clínico do prontuário.
As telas administrativas devem respeitar a segregação definida pelas regras de
negócio.

## 4. Funcionalidades e fluxos principais

### Cadastro, vínculo e autenticação

O cadastro público disponível é o de aluno. O cadastro exige senha que atenda
às regras de força e o aceite do termo de consentimento; o aceite, sua data e a
versão do termo são persistidos.

O vínculo com a Unifor pode ser verificado por uma integração institucional ou
por uma base importada pela coordenação. A disponibilidade e a qualidade dessas
fontes dependem dos dados e serviços fornecidos pela instituição. Quando não é
possível confirmar o vínculo automaticamente, o estado pode ficar pendente para
conferência.

Cadastro de profissionais e administradores não é público: é uma operação
administrativa.

### Agenda e atendimento

O profissional publica horários disponíveis. O aluno seleciona horário, área,
modalidade e, quando aplicável, local. Ao agendar, o serviço valida, entre
outras coisas:

- se o aluno está autenticado e pode agendar;
- se o horário existe, está publicado e ainda está disponível;
- se o horário está no futuro e não conflita com bloqueios do calendário;
- se o profissional atende na área escolhida;
- se o aluno não tem outro atendimento aberto na mesma área;
- se as regras de faltas permitem um novo agendamento.

A reserva usa uma transação e bloqueios no banco para reduzir a possibilidade de
dois alunos reservarem o mesmo horário simultaneamente. A confirmação muda o
horário para indisponível e registra o atendimento. O sistema também trata
cancelamento, remarcação, finalização, falta e justificativa de falta conforme
as permissões e prazos implementados.

O calendário acadêmico permite que a coordenação cadastre datas bloqueadas; os
horários nessas datas não devem ser publicados ou agendados. O projeto não
representa, por si só, uma validação de todos os expedientes ou calendários
institucionais oficiais.

### Solicitações de adaptação e anexos

O aluno cria e acompanha solicitações. Profissionais podem analisar somente
solicitações que estejam dentro da área ou atribuição autorizada. A coordenação
acompanha os fluxos administrativos sem ganhar acesso automático ao conteúdo
clínico ou a anexos restritos.

Anexos têm limites e validações de tipo e tamanho. A configuração admite
armazenamento de arquivos e há conteúdo de anexos persistido no banco; arquivos
legados gravados em diretório exigem armazenamento durável em produção. O disco
efêmero de um container não deve ser tratado como armazenamento permanente.

### Conversas, avisos e notificações

Conversas e mensagens são limitadas aos participantes autorizados. A conversa
entre aluno e profissional depende de vínculo de atendimento atual ou anterior.
Há também comunicação com a coordenação. Mensagens podem ser marcadas como
lidas.

Avisos institucionais são publicados pela administração. Notificações internas
informam eventos como agendamento, mudanças de status e cadastro. Essas
notificações são registros dentro da aplicação; não significam necessariamente
envio de SMS, push ou e-mail.

### Prontuário e histórico clínico

O prontuário inclui informações de atendimento clínico e é acessível somente ao
profissional responsável. O conteúdo é cifrado com **AES-256-GCM** antes de
ser armazenado. A chave vem de `PAP_CLINICAL_KEY`; perdê-la impede a leitura dos
registros cifrados com aquela chave.

Correções são registradas como novos registros de correção, em vez de alterar
silenciosamente o conteúdo histórico. As regras do backend também impedem que
aluno ou administrador acessem o conteúdo clínico.

**A proteção criptográfica não substitui controle de acesso, gestão da chave,
backups seguros, retenção ou revisão institucional.** A chave deve ser forte,
privada, armazenada fora do Git e mantida com um processo seguro de backup e
rotação compatível com os dados existentes.

### LGPD e auditoria

O titular pode exportar seus dados e registrar solicitações de acesso, correção
ou exclusão. A exclusão de conta é tratada como anonimização/desativação em
fluxos previstos; registros históricos necessários não são necessariamente
apagados fisicamente.

O aspecto `AcessoDadosPessoaisAspect` registra operações anotadas, incluindo
identificadores do ator e do titular, recurso, finalidade, operação, resultado e
data. Não grava o conteúdo pessoal acessado. A coordenação pode consultar a
trilha pelas rotas administrativas autorizadas.

Essa auditoria é seletiva: cobre os métodos anotados, não automaticamente cada
leitura do sistema. Ela é *fail-open*: se a gravação falhar, o erro é registrado
no log e a requisição prossegue. A trilha não é inviolável contra alguém com
acesso administrativo direto ao banco.

### Relatórios

Os relatórios administrativos oferecem resumos e exportações CSV/PDF com dados
agregados, por exemplo por período, área ou status. O contrato documenta que os
relatórios não devem expor dados pessoais de alunos. A existência de uma rota de
relatório não comprova desempenho sob carga nem substitui testes de validação
dos números apresentados.

### Recuperação de senha e e-mail

A recuperação usa código enviado ao e-mail cadastrado por meio do Resend. O
código é armazenado como hash, tem prazo e limite de tentativas. Respostas
genéricas são usadas para não revelar se uma conta existe. Sem configuração
válida de `RESEND_API_KEY` e `PAP_EMAIL_FROM`, a entrega de e-mail não estará
operacional.

## 5. Autenticação, autorização e dados

### Sessões do navegador

O site usa sessão HTTP. Após login, o backend mantém a identidade e o perfil no
contexto da sessão; o navegador envia o cookie nas requisições. A sessão tem
expiração configurada e, no perfil produtivo, o cookie é `HttpOnly`,
`SameSite=Lax` e `Secure`.

Operações de escrita autenticadas validam a origem da requisição para reduzir
risco de CSRF. A interface e a API devem ser servidas pela mesma origem conforme
o desenho atual.

### JWT para clientes de API

JWT é um modo opcional para clientes de API; não substitui a sessão usada pelo
frontend. `POST /auth/token` emite um access token Bearer quando
`PAP_JWT_SECRET` está definido. O token tem validade padrão de 15 minutos e o
interceptor aplica as mesmas regras de perfil das sessões. O estado atual não
implementa refresh token.

**JWT não é sinônimo de OAuth.** Não há aqui um servidor de autorização OAuth 2.0
ou um fluxo de login federado. A emissão/validação JWT própria é uma
implementação específica do projeto e deve ser revisada antes de ser usada em
produção como fronteira de segurança para integrações externas.

### Proteções e limites

- Senhas são codificadas com BCrypt; nunca devem ser armazenadas em texto puro.
- Os DTOs controlam o que entra e sai das rotas; respostas não devem expor
  senhas.
- O interceptor aplica autenticação e autorização por perfil; os serviços
  também fazem verificações de propriedade e relacionamento em operações
  sensíveis.
- Conteúdo clínico tem cifragem em repouso, mas a aplicação precisa da chave
  correta para decifrá-lo.
- Uploads têm limites de tamanho e validações do arquivo.
- HTTPS e domínio dependem da configuração do provedor de hospedagem.
- Não há evidência nesta documentação de teste formal de penetração, auditoria
  jurídica, certificação LGPD ou teste de carga.

## 6. POA/AOP (Programação Orientada a Aspectos)

POA separa preocupações transversais — tarefas que envolvem vários endpoints —
das regras principais dos controllers e serviços.

### Auditoria de acesso a dados pessoais

`@AcessoDadosPessoais` marca métodos cuja execução deve ser auditada.
`AcessoDadosPessoaisAspect` intercepta a chamada, deixa o método executar e
registra o resultado. O registro inclui o sucesso ou a classe do erro, sem
salvar a resposta completa.

### Medição de desempenho

`TempoRespostaAspect` mede métodos dos `@RestController`. Quando a execução
ultrapassa `pap.desempenho.limite-ms` (padrão de 2000 ms), gera um aviso no log.
Isso é um alerta operacional, não uma medição de SLA nem um teste de carga.

O teste unitário dos aspectos verifica o comportamento do proxy e os limites; a
CI executa os testes e gera o JAR, mas não representa um benchmark de produção.

## 7. Padrões e princípios de projeto

O documento [`PADROES-DE-PROJETO.md`](PADROES-DE-PROJETO.md) mostra exemplos
existentes no código:

| Padrão | Exemplo no PAP |
|---|---|
| Proxy | Proxies do Spring AOP executam auditoria e medição antes/depois de controllers |
| Observer / publish-subscribe | `AlunoService` publica evento; listeners reagem ao cadastro |
| Chain of Responsibility | Interceptores de autorização deixam a requisição seguir ou a encerram |
| Adapter | `CampoClinicoConverter` adapta a criptografia ao conversor esperado pelo JPA |
| Repository | Interfaces Spring Data encapsulam consultas e persistência |
| DTO | Objetos de entrada/saída separam contrato HTTP de entidades JPA |

Também existem separações de responsabilidade entre controllers, services e
repositories, e serviços dependem de abstrações de repositório. Isso é evidência
de princípios relacionados a SOLID/GRASP, mas não significa que cada classe
tenha sido formalmente avaliada ou que todas as responsabilidades estejam
perfeitamente distribuídas.

## 8. Kafka e o evento de cadastro

### Fluxo atual

```text
AlunoService salva o aluno
        |
        +--> publica AlunoCadastradoEvento em memória
                    |
                    +--> após o commit da transação, o producer envia ao Kafka
                                |
                                +--> tópico pap.aluno.cadastrado
                                            |
                                            +--> consumer valida a mensagem
                                                       |
                                                       +--> handler cria notificações
```

O evento usa uma chave baseada no identificador do aluno e contém versão,
identificador do evento, curso, estado do vínculo e data. Não inclui nome,
e-mail ou telefone, mas identificadores e curso ainda podem ser dados
pseudonimizados, não necessariamente anônimos.

O consumidor cria uma notificação de boas-vindas e, quando o vínculo está
pendente ou não verificado, avisa administradores ativos. O handler verifica se
notificações semelhantes já existem para evitar duplicações comuns em
reentregas.

### Falhas e garantias

- O Kafka é desligado por padrão; `PAP_KAFKA_ENABLED=true` o habilita.
- O cadastro é confirmado antes da publicação. Uma falha de envio é registrada
  no log e não desfaz o cadastro.
- Falhas de consumo podem ser repetidas; mensagens inválidas podem ir para a
  DLT `<tópico>.DLT`.
- A implementação atual não tem outbox persistente. Se o processo cair depois
  do commit e antes de concluir o envio, a publicação pode se perder.
- A consulta de idempotência não é, por si só, uma garantia atômica contra duas
  execuções concorrentes. Não trate o exemplo como entrega exatamente uma vez.

O Docker Compose local sobe um broker Kafka de nó único para demonstração. No
Render, o Compose não é usado e Kafka permanece desligado por padrão. Para
executar Kafka no Render seria necessário um broker acessível pela aplicação,
credenciais/rede apropriadas e variáveis de configuração correspondentes.

RabbitMQ não está implementado. Kafka e RabbitMQ são tecnologias alternativas
de mensageria; demonstrar uma não significa que a outra exista no sistema.

## 9. Docker e execução

### Execução sem Docker (desenvolvimento)

Requer JDK 21. No PowerShell:

```powershell
cd paponline
$env:SPRING_PROFILES_ACTIVE = "local"
.\gradlew.bat bootRun
```

No Linux/macOS:

```bash
cd paponline
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

O perfil `local` usa H2 em arquivo. O seed de demonstração e o console H2 vêm
desligados por padrão.

### Docker Compose (ambiente local integrado)

Na raiz do repositório, preparar `.env` com valores próprios e iniciar:

```bash
cp .env.example .env
docker compose up --build
```

O Compose sobe:

| Serviço | Função |
|---|---|
| `app` | Aplicação Java, porta local 8080 |
| `db` | PostgreSQL 16 |
| `kafka` | Broker Kafka KRaft para a demonstração do evento |

O app espera o banco e o broker ficarem saudáveis. Abra
<http://localhost:8080>. `docker compose ps` mostra o estado; `docker compose
logs -f app` acompanha a inicialização e o processamento. `Ctrl+C` interrompe
os serviços em primeiro plano; `docker compose down` encerra os containers sem
apagar os volumes. `docker compose down -v` apaga também os dados persistidos e
deve ser usado somente quando isso for intencional.

O `Dockerfile` é multi-stage: uma imagem JDK compila, testa e empacota a
aplicação; uma imagem JRE menor executa o JAR. A imagem também define um
healthcheck HTTP em `/health`.

### Arquivos de ambiente e segredos

`.env` é configuração local e não deve ser commitado. `.env.example` é apenas
um modelo; seus valores existentes no histórico Git devem ser considerados
públicos. Gere segredos novos e exclusivos para qualquer ambiente real. Não
reutilize valores do exemplo nem publique `.env`.

`PAP_CLINICAL_KEY` é especialmente importante: sem a chave original, os
registros clínicos cifrados não podem ser decifrados. A chave não deve ser
rotacionada sem um plano de recifragem dos dados.

## 10. Render e operação hospedada

O Render executa o `Dockerfile` da aplicação, não o `docker-compose.yml`. A
aplicação precisa de um PostgreSQL provisionado separadamente e das variáveis de
ambiente adequadas, incluindo perfil `prod`, URL/usuário/senha do banco,
`PAP_CLINICAL_KEY` e versão do termo. Configurações de e-mail são necessárias
para recuperação de senha.

O endpoint `/health` retorna `{"status":"UP"}`. O Render pode consultá-lo para
verificar se a aplicação responde e está pronta para receber tráfego. Esse
health check **não** valida login, cadastro, Kafka, envio de e-mail, integridade
dos dados nem desempenho.

No Render, Kafka fica desligado por padrão. A publicação do app e o teste local
com Compose não provam que existe um broker remoto. Também é necessário planejar
armazenamento persistente, backups, gestão de segredos, domínio/HTTPS e schema do
banco. O ambiente de produção não deve depender do disco efêmero de um
container.

## 11. Testes e integração contínua

Comandos básicos, dentro de `paponline`:

```bash
./gradlew clean test bootJar
```

No Windows PowerShell:

```powershell
.\gradlew.bat clean test bootJar
```

O projeto possui testes de serviços, validações, autorização, sessões/JWT,
aspectos, serialização e tratamento do evento Kafka. A CI do GitHub executa
`clean test bootJar` com Java 21. Os testes automatizados não equivalem a:

- um teste de carga para comprovar limites de latência ou número de usuários;
- um teste do Render com PostgreSQL e Resend reais;
- uma revisão de segurança ou privacidade;
- um teste integrado com broker em todas as execuções da CI.

Para demonstrar Kafka localmente, faça um cadastro e confira os logs da
aplicação para identificar o mesmo `eventoId` nas mensagens de publicado e
consumido. O roteiro detalhado de leitura do tópico e da DLT está em
[`POA-MENSAGERIA-DOCKER-JWT.md`](POA-MENSAGERIA-DOCKER-JWT.md).

## 12. O que o sistema não afirma

Para apresentar o projeto com precisão, diferencie o que já existe de
infraestrutura ou garantia ainda não demonstrada:

- é um monólito, não um sistema de microserviços;
- Kafka existe no código e no Compose local, mas não fica ligado no Render por
  padrão;
- RabbitMQ e OAuth 2.0 não estão implementados;
- JWT é opcional para API e não substitui a sessão do navegador;
- não há outbox persistente para garantir recuperação de eventos após falha do
  processo;
- logs de tempo de resposta não provam um SLA ou capacidade sob carga;
- health check indica disponibilidade básica, não sucesso de todos os fluxos;
- a auditoria AOP cobre métodos anotados e não torna a trilha inviolável;
- publicação em um provedor não substitui backups, armazenamento durável,
  rotação de chaves, validação institucional ou revisão de produção.

## 13. Roteiro curto para apresentação

1. Explique que o PAP Online reúne as atividades de alunos, profissionais e
   coordenação numa aplicação web monolítica.
2. Mostre o fluxo de camadas: navegador → controller → service → repository →
   banco.
3. Demonstre uma funcionalidade de negócio, como cadastro e agendamento, e
   explique as verificações de permissão e disponibilidade.
4. Explique a proteção do prontuário: acesso restrito ao profissional
   responsável e conteúdo cifrado.
5. Mostre POA, os padrões documentados e, se o Compose estiver ligado, o evento
   Kafka publicado e consumido.
6. Termine distinguindo a demonstração local do ambiente Render e cite as
   limitações da seção anterior.

## 14. Glossário

| Termo | Significado |
|---|---|
| API | Interface HTTP usada pela aplicação web ou por clientes externos |
| AOP / POA | Programação Orientada a Aspectos; executa preocupações transversais ao redor de métodos |
| DTO | Objeto que define dados de entrada ou saída sem expor diretamente a entidade persistida |
| DLT | Dead Letter Topic; tópico de destino para mensagem que não pôde ser processada |
| Entity / entidade | Representação de um registro de domínio persistido pelo JPA |
| JWT | Token assinado usado para autenticação de clientes de API; não é, por si só, OAuth |
| JPA | API Java para persistência relacional; Hibernate é a implementação usada pelo projeto |
| Monólito | Aplicação implantada como uma unidade, ainda que organizada em camadas e módulos |
| Observer | Padrão no qual interessados reagem a um evento publicado pelo emissor |
| Repository | Abstração de acesso e consulta a dados |
| Sessão HTTP | Estado de autenticação mantido pelo servidor e associado a um cookie do navegador |
| Service | Componente que executa regras e coordena operações de negócio |

## Documentação relacionada

- [Contrato do backend, rotas, permissões e rastreabilidade](../paponline/CONTRATO-BACKEND.md)
- [Padrões de projeto identificados no código](PADROES-DE-PROJETO.md)
- [POA, Kafka, Docker e JWT: decisões e testes](POA-MENSAGERIA-DOCKER-JWT.md)
- [Especificação de requisitos do PAP Online](Especifica%C3%A7%C3%A3o%20de%20Requisitos%20de%20Software%20%E2%80%94%20PAP%20Online.md)
