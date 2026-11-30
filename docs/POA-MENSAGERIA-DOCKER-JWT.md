# POA, Kafka, Docker e JWT — decisões e como testar

Este documento cobre os quatro itens técnicos acrescentados nesta etapa. Os padrões de projeto estão em [`PADROES-DE-PROJETO.md`](PADROES-DE-PROJETO.md). O PAP continua sendo **um monólito**: o Kafka é usado dentro da própria aplicação, que é ao mesmo tempo produtora e consumidora. Isso desacopla a reação ao cadastro sem criar outro serviço.

## 1. POA (Spring AOP)

| Aspecto | O que faz | Onde se aplica |
|---|---|---|
| `aop/AcessoDadosPessoaisAspect` | Grava na tabela `registro_acesso_dados` quem acessou dados pessoais: usuário, perfil, recurso, finalidade, titular, operação, sucesso/erro e data. Só grava identificadores, nunca o conteúdo | Métodos anotados com `@AcessoDadosPessoais`: `GET /alunos`, `GET /alunos/{id}`, `GET /atendimentos/aluno/{alunoId}`, `GET /lgpd/meus-dados` |
| `aop/TempoRespostaAspect` | Registra um `WARN` quando um endpoint passa de `pap.desempenho.limite-ms` (padrão 2000 ms, o RNF de desempenho) | Todos os `@RestController` |

Por que não duplica nada:
- **O prontuário não foi anotado.** Ele já tem trilha própria em `AuditoriaAtendimentoService`.
- **Os relatórios CSV/PDF também não.** São agregados (RGN15) e não contêm dados pessoais.
- **Acesso do próprio titular fica de fora quando não interessa.** Com `registrarProprioTitular = false`, o aluno abrindo o próprio perfil não gera registro, e a trilha mostra só os acessos de terceiros.

**Falhas.** Se a gravação da trilha falhar, a requisição continua e o erro vai para o log (fail-open). Essa é uma decisão de disponibilidade; para tornar a falha bloqueante, basta propagar a exceção em `gravar`.

**Consulta (ADMIN).** `GET /lgpd/admin/acessos` mostra os últimos 200 registros, e `GET /lgpd/admin/acessos?titularId=15` filtra por estudante.

## 2. Kafka — evento `aluno.cadastrado`

**Por que Kafka e não RabbitMQ.** Os dois serviriam. A ficha de avaliação cita Kafka e `student.created` como exemplo, e o Kafka em modo KRaft roda em **um único container**, sem Zookeeper.

Fluxo:

```
POST /alunos → AlunoService.criar → save → publishEvent(AlunoCadastradoEvento)
   → (após commit) AlunoCadastradoKafkaProducer → tópico pap.aluno.cadastrado (chave = alunoId)
   → AlunoCadastradoKafkaConsumer → AlunoCadastradoHandler
        • notificação de boas-vindas ao estudante
        • se vínculo PENDENTE/NAO_VERIFICADO: aviso à coordenação para conferir
```

**Payload** (JSON, versão 1). Leva só identificadores, sem nome, e-mail ou telefone:

```json
{"eventoId":"…uuid…","tipo":"aluno.cadastrado","versao":1,"alunoId":42,"curso":"Psicologia","vinculoStatus":"PENDENTE","ocorridoEm":"2026-11-30T10:00:00"}
```

**Tratamento de falhas:**

| Situação | Comportamento |
|---|---|
| Broker fora do ar na produção | O cadastro **não** falha: o evento só é enviado após o commit. O produtor espera no máximo 3 s (`max.block.ms`) e registra `ERROR` com `eventoId` e `alunoId` |
| Erro transitório no consumo (ex.: banco) | `DefaultErrorHandler` tenta mais 3 vezes, com 1 s de intervalo (`pap.kafka.retry.*`) |
| Esgotou as tentativas | A mensagem vai para `pap.aluno.cadastrado.DLT`, com cabeçalhos da exceção |
| Mensagem inválida (JSON quebrado, sem `alunoId`) | `EventoInvalidoException`: **sem** novas tentativas, direto para a DLT |
| Mensagem repetida (entrega "pelo menos uma vez") | O handler é idempotente: não cria notificação duplicada |
| Aluno excluído antes do consumo | O evento é ignorado e registrado em log |

**Ligar e desligar.** `PAP_KAFKA_ENABLED` vem `false` por padrão, inclusive no Render. Desligado, nenhum bean conecta ao broker e o comportamento é igual ao anterior. O docker compose liga o Kafka.

## 3. Docker

- `paponline/Dockerfile` não mudou: continua sendo o usado pelo Render. Só o `.dockerignore` passou a excluir `data/` (H2 local) e `.env`.
- `docker-compose.yml`, na raiz, sobe `app`, `db` (PostgreSQL 16) e `kafka` (Apache Kafka 3.9.1, KRaft). Usa healthchecks, e o app só inicia com banco e broker saudáveis.
- Os segredos vêm do arquivo `.env`, que não é versionado (`.gitignore`); `.env.example` serve de modelo. O compose **não sobe** sem `POSTGRES_PASSWORD` e `PAP_CLINICAL_KEY` (`${VAR:?}`).
- O app roda com o perfil `prod`. A única diferença local é `SERVER_SERVLET_SESSION_COOKIE_SECURE=false`, porque o acesso é por `http://localhost`.

```bash
cp .env.example .env     # preencha POSTGRES_PASSWORD e PAP_CLINICAL_KEY (e, se quiser, PAP_JWT_SECRET)
docker compose up --build
# http://localhost:8080
```

O primeiro build roda `gradlew clean test bootJar` dentro da imagem, como no Render, e por isso leva alguns minutos.

**Demonstrar o evento ponta a ponta:**

```bash
# 1. Cadastre um aluno pela tela (ou POST /alunos) e veja no log do app:
docker compose logs -f app | grep kafka
#    [kafka] aluno.cadastrado publicado (eventoId=…, alunoId=…)
#    [kafka] aluno.cadastrado consumido (eventoId=…, alunoId=…)

# 2. Leia o tópico diretamente:
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server kafka:9092 --topic pap.aluno.cadastrado --from-beginning

# 3. Teste a DLT publicando uma mensagem inválida:
docker compose exec kafka sh -c 'echo "lixo" | /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --topic pap.aluno.cadastrado'
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server kafka:9092 --topic pap.aluno.cadastrado.DLT --from-beginning

# 4. Resiliência: com o broker parado, o cadastro continua funcionando (só registra ERROR):
docker compose stop kafka
```

O estudante recebe a notificação "Bem-vindo(a) ao PAP Online" no sino. Se o vínculo ficou pendente, os administradores recebem "Vínculo de estudante a conferir".

## 4. JWT

### Avaliação de impacto e decisão

Hoje a autenticação é por sessão HTTP com cookie HttpOnly, SameSite=Lax e Secure em produção, mais a checagem de `Origin`/`Referer` nas escritas. Todo o frontend usa `fetch(..., {credentials: 'include'})`, e os services leem o usuário pelo `SessionContext`.

Trocar a sessão por JWT exigiria uma de duas coisas:
- **guardar o token em `localStorage`**, o que expõe o token a XSS (hoje o cookie HttpOnly não é legível por script);
- **guardar o token em cookie**, o que mantém o mesmo modelo da sessão e não acrescenta nada.

Nos dois casos seria preciso reescrever o fluxo do frontend inteiro, e perderíamos o logout imediato que a sessão oferece.

**Decisão: JWT complementar, não substitutivo.**
- O navegador continua com a sessão. Nenhuma tela mudou.
- Clientes de API (integrações, testes automatizados, um futuro app) usam `POST /auth/token` e o cabeçalho `Authorization: Bearer <token>`.
- O `AuthorizationInterceptor` aceita os dois e aplica **as mesmas regras de perfil**, num método único. O `SessionContext` é preenchido igual, então os services não mudaram.

### Segurança

- **Algoritmo e chave.** HS256 com `PAP_JWT_SECRET`, mínimo de 32 bytes; com chave menor a aplicação não sobe. Sem a variável, o JWT fica desabilitado (`/auth/token` responde 404 e Bearer recebe 401).
- **Validade curta.** 15 minutos (`PAP_JWT_EXPIRACAO_MINUTOS`), sem refresh token.
- **Validação estrita.** Só aceita `alg=HS256`, o que rejeita `none` e troca de algoritmo. A assinatura é comparada em tempo constante, e o validador confere `exp`, `iss`, `sub` e um perfil conhecido.
- **Revogação prática.** A cada requisição o interceptor confere se a conta continua ativa e não suspensa. Suspender ou excluir corta o acesso na hora, mesmo com o token válido.
- **Sem CSRF.** Requisições com Bearer não passam pela checagem de origem, porque o navegador não envia o token sozinho.
- **Sem dependência externa.** A implementação usa `javax.crypto.Mac` (HMAC-SHA256) do JDK e Jackson, já presente no projeto.

### Exemplo

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/auth/token -H 'Content-Type: application/json' \
  -d '{"identifier":"admin@exemplo.edu","password":"SuaSenha1","requestedRole":"admin"}' | jq -r .access_token)

curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/lgpd/admin/acessos   # 200 (ADMIN)
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/prontuarios/pacientes # 403 (regra RGN06 mantida)
```

Resposta de `/auth/token`: `{ "access_token", "token_type": "Bearer", "expires_in": 900, "id", "nome", "email", "tipo", "fotoUrl" }`.

## 5. Testes acrescentados

| Teste | Cobre |
|---|---|
| `AcessoDadosPessoaisAspectTest` | Proxy AOP real: grava acesso de terceiro, ignora o próprio titular, registra falha e propaga a exceção, não derruba a requisição se a trilha falhar |
| `TempoRespostaAspectTest` | Proxy de `@RestController`, propagação de resultado e exceção, limite de 2 s |
| `AlunoCadastradoEventoTest` | JSON ida e volta, payload sem dados pessoais, mensagens inválidas, campos desconhecidos |
| `AlunoCadastradoHandlerTest` | Boas-vindas, aviso à coordenação só com vínculo pendente, idempotência, aluno removido |
| `AlunoCadastradoKafkaTest` | Produtor (tópico/chave, falha síncrona e assíncrona sem afetar o cadastro) e consumidor (inválido → exceção não reprocessável; erro transitório sobe para retry) |
| `JwtServiceTest` | Emissão e validação, expiração, adulteração, outra chave, `alg=none`, chave curta, desabilitado |
| `AuthorizationInterceptorJwtTest` | Paridade sessão × JWT em 19 combinações de rota e perfil, 401 e 403, conta suspensa ou excluída, sem Origin, JWT desligado |
| `AlunoCadastroAutenticacaoIntegrationTest` (2 novos) | `POST /alunos` publica o evento de domínio; `/auth/token` + Bearer com as regras de perfil, sem criar sessão |

O fluxo com broker real (produção, consumo e DLT) é demonstrado pelo docker compose (seção 3). Não há teste com Kafka embarcado, para não deixar o build do Render mais lento nem dependente de rede.
