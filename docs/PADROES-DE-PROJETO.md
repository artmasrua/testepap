# Padrões de projeto no PAP Online

Este documento lista os padrões que **existem no código**, com o arquivo e o trecho onde aparecem. Dois deles foram acrescentados nesta etapa: Proxy (via POA) e Observer (evento `aluno.cadastrado`). Os demais já estavam presentes e estão apenas documentados. Nenhuma abstração foi criada só para "ter o padrão".

Caminhos relativos a `paponline/src/main/java/com/br/unifor/paponline/`.

| # | Padrão | Onde | Situação |
|---|---|---|---|
| 1 | Proxy | `aop/AcessoDadosPessoaisAspect`, `aop/TempoRespostaAspect` | novo |
| 2 | Observer (publish/subscribe) | `mensageria/AlunoCadastradoEvento` e classes vizinhas | novo |
| 3 | Chain of Responsibility | `config/AuthorizationInterceptor` + `config/WebMvcConfig` | existente, ajustado |
| 4 | Adapter | `entidades/CampoClinicoConverter` | existente |
| 5 | Repository | `repository/*Repository` | existente |
| 6 | Data Transfer Object (DTO) | `dto/*` | existente |

## 1. Proxy (via Spring AOP)

**Problema.** Duas tarefas precisam rodar em volta de vários endpoints sem que o código de negócio saiba disso:
- registrar quem acessou dados pessoais de estudantes (LGPD);
- medir o tempo de resposta (RNF de desempenho).

**Como o padrão aparece.** O Spring cria um *proxy* (CGLIB) para cada controller afetado. O cliente chama o proxy, que executa o *advice* e depois delega ao objeto real (`pjp.proceed()`).

```java
// controller/AlunoController.java
@GetMapping("/{id}")
@AcessoDadosPessoais(recurso = "ALUNO_PERFIL", finalidade = "Consulta de dados cadastrais do estudante",
        titularParametro = "id", registrarProprioTitular = false)
public AlunoResponse buscar(@PathVariable Long id) { ... }

// aop/AcessoDadosPessoaisAspect.java
@Around("@annotation(acesso)")
public Object registrar(ProceedingJoinPoint pjp, AcessoDadosPessoais acesso) throws Throwable {
    ...
    Object resultado = pjp.proceed();      // delega ao controller real
    if (registrar) gravar(pjp, acesso, sessao, titularId, true, null);
    return resultado;
}
```

O teste `AcessoDadosPessoaisAspectTest` monta o proxy com `AspectJProxyFactory`. Ele mostra que o método anotado não contém nenhuma linha de auditoria e mesmo assim a trilha é gravada.

## 2. Observer (publish/subscribe)

**Problema.** Depois do cadastro de um estudante, outras partes do sistema reagem: boas-vindas e aviso à coordenação quando o vínculo não foi confirmado. O `AlunoService` não deve conhecer esses interessados nem depender do Kafka.

**Como o padrão aparece.** São dois níveis:

1. **Em memória.** O `AlunoService` (sujeito) publica `AlunoCadastradoEvento` com o `ApplicationEventPublisher`. O `AlunoCadastradoKafkaProducer` é o observador, via `@TransactionalEventListener`.
2. **Entre processos.** O produtor publica no tópico `pap.aluno.cadastrado`. O `AlunoCadastradoKafkaConsumer` assina o tópico e delega ao `AlunoCadastradoHandler`.

```java
// service/AlunoService.java — o sujeito não conhece os observadores
Aluno salvo = repository.save(aluno);
eventos.publishEvent(AlunoCadastradoEvento.de(salvo));

// mensageria/AlunoCadastradoKafkaProducer.java — observador
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
public void publicar(AlunoCadastradoEvento evento) { kafkaTemplate.send(topico, chave, evento.paraJson()) ... }
```

Com o Kafka desligado (padrão), não há observador registrado e o cadastro funciona exatamente como antes.

## 3. Chain of Responsibility

**Problema.** Cada requisição precisa passar por autenticação (sessão **ou** JWT), checagem de origem e regras de perfil antes de chegar ao controller.

**Como o padrão aparece.** O Spring MVC monta uma cadeia de `HandlerInterceptor`s. `WebMvcConfig` registra o `AuthorizationInterceptor` nessa cadeia. Em `preHandle`, o interceptor decide entre duas saídas:
- devolve `true` e passa a requisição adiante;
- responde 401/403 e interrompe a cadeia.

```java
// config/AuthorizationInterceptor.java
if (bearer != null) {
    return autenticarPorToken(request, response, path, bearer);   // pode encerrar com 401/403
}
...
if (!autorizado(request.getMethod(), path, sessaoUsuarioId, sessaoPerfil)) {
    escreverErro(response, HttpStatus.FORBIDDEN, "Você não tem permissão para esta operação.");
    return false;                                                    // interrompe a cadeia
}
return true;                                                         // segue para o próximo elo
```

Nesta etapa as regras de perfil foram extraídas para um único método, `autorizado(metodo, path, usuarioId, perfil)`. A sessão e o JWT usam exatamente as mesmas regras, e o `AuthorizationInterceptorJwtTest` compara os dois caminho a caminho.

## 4. Adapter

**Problema.** O JPA espera um `AttributeConverter<String,String>`. A cifragem do prontuário está em `util/CriptografiaClinica`, que tem outra interface (cifrar/decifrar com chave AES-GCM).

**Como o padrão aparece.** `CampoClinicoConverter` implementa a interface que o Hibernate conhece (`convertToDatabaseColumn`/`convertToEntityAttribute`) e repassa as chamadas para `CriptografiaClinica`. Assim, a entidade `RegistroAtendimento` só declara `@Convert(converter = CampoClinicoConverter.class)`.

## 5. Repository

As interfaces em `repository/` estendem `JpaRepository`. A consulta é declarada pelo nome do método, e o Spring Data gera a implementação. Exemplos:
- `RegistroAcessoDadosRepository.findTop200ByOrderByOcorridoEmDesc()`;
- `NotificacaoRepository.existsByUsuarioIdAndTipoAndReferenciaId(...)`, usada para o consumo idempotente.

Os services dependem dessas interfaces e não de SQL ou de `EntityManager`, por isso são testados com mocks (`AlunoCadastradoHandlerTest`).

## 6. Data Transfer Object (DTO)

As classes em `dto/` separam o contrato HTTP das entidades JPA:
- `AlunoCadastroRequest` recebe a senha;
- `AlunoResponse` nunca a devolve.

O payload do evento Kafka (`AlunoCadastradoEvento`) também funciona como DTO. Ele leva só identificadores e dados não sensíveis (sem nome, e-mail ou telefone), e o teste `AlunoCadastradoEventoTest.payloadNaoLevaDadosPessoaisAoBroker` garante isso.
