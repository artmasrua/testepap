# Contrato e estado técnico — PAP Online

Este contrato descreve o código atualmente presente, não uma promessa de funcionalidades futuras. O projeto é um monólito: o Spring Boot serve a API e os arquivos estáticos em `src/main/resources/static/`. A stack é Java 21, Spring Boot 4.1, Spring MVC, Spring Data JPA, Hibernate, H2/PostgreSQL e Gradle.

## Sessão, autorização e dados pessoais

- `/auth/login` autentica e cria sessão HTTP; a identidade e o perfil são derivados da conta, não de `requestedRole`. O identificador da sessão é regenerado no login e o logout invalida a sessão.
- `/auth/token` (opcional, só com `PAP_JWT_SECRET`) emite um access token JWT HS256 de 15 minutos para clientes de API, com as mesmas credenciais do login e sem criar sessão. Com `Authorization: Bearer`, o `AuthorizationInterceptor` aplica **as mesmas regras de perfil** da sessão, confere a cada requisição se a conta segue ativa e não suspensa, e dispensa a checagem de origem (o token não é enviado automaticamente pelo navegador). A interface web continua usando sessão. Decisão em `docs/POA-MENSAGERIA-DOCKER-JWT.md`.
- A sessão expira após 30 minutos. O cookie é HttpOnly, SameSite=Lax e Secure no perfil `prod`.
- Operações mutáveis de sessões autenticadas validam `Origin`/`Referer` e bloqueiam contexto `Sec-Fetch-Site: cross-site`. A interface deve ser servida pela mesma origem. Requisições de escrita sem origem/referer são recusadas.
- As rotas de usuário retornam DTOs de aluno, profissional e administrador. A entidade também ignora a senha na serialização. O segredo de recuperação não tem endpoint de leitura.
- `POST /alunos` é o único cadastro público. `POST /profissionais`, `/admins` e alterações administrativas exigem ADMIN. Alunos consultam seus próprios dados; profissionais consultam alunos/atendimentos com vínculo. Há verificação adicional nos serviços para dados sensíveis.
- Alunos só veem suas notificações e solicitações. Conversas e mensagens exigem participação; a conversa aluno-profissional requer atendimento registrado. O profissional só vê documentos de solicitações de sua área ou atribuídas a ele; o aluno só os próprios. Administradores não recebem conteúdo de anexos ou solicitações.
- O conteúdo clínico fica em `RegistroAtendimento`, cifrado com AES-256-GCM (chave `PAP_CLINICAL_KEY`). Só o profissional responsável grava e lê; o setor administrativo recebe apenas dados de agenda (RGN06).
- Acessos a dados pessoais de estudantes por terceiros (`GET /alunos`, `GET /alunos/{id}`, `GET /atendimentos/aluno/{id}`) e a exportação do titular (`/lgpd/meus-dados`) são gravados pelo aspecto `AcessoDadosPessoaisAspect` na trilha imutável `registro_acesso_dados` (só identificadores), consultável em `GET /lgpd/admin/acessos[?titularId=]` (ADMIN).
- Exclusão de contas é anonimização/desativação, mantendo os IDs de relacionamentos e registros. Exclusão física de atendimentos foi bloqueada para preservar histórico. O titular exporta os próprios dados (`/lgpd/meus-dados`) e registra pedidos de acesso, correção e exclusão (`/lgpd/solicitacoes`), respondidos pela coordenação (`/lgpd/admin/solicitacoes`).

## Recuperação de senha e e-mail

`POST /auth/recuperar` aceita `identifier` (e-mail ou telefone normalizado). A conta é localizada e o código de seis dígitos é enviado ao e-mail cadastrado usando a API HTTPS do Resend. O código é salvo com BCrypt somente depois que o Resend aceita o envio, expira em 15 minutos, tem até cinco tentativas e o envio é limitado a um por minuto e cinco por dia por conta. Uma nova solicitação invalida códigos anteriores antes da tentativa de envio; se a entrega falhar, nenhum código novo é salvo. Senhas iguais à atual são recusadas.

O endpoint nunca devolve o código. Contas inexistentes e falhas na entrega recebem o mesmo HTTP 200 e o mesmo corpo genérico: `Se o endereço estiver cadastrado, você receberá as instruções de recuperação.` Assim, a resposta não confirma se a conta existe nem afirma que o e-mail foi enviado. Falhas operacionais são registradas somente com metadados diagnósticos seguros (código, classe técnica ou status HTTP), sem e-mail, código, token ou credenciais.

Configure `RESEND_API_KEY` e `PAP_EMAIL_FROM` no ambiente. O endereço remetente deve pertencer a domínio verificado no Resend. A suíte automatizada usa servidor HTTP simulado; não envia e-mails reais.

## Rotas principais

| Grupo | Regras relevantes |
|---|---|
| `/auth` | Login, sessão, logout, recuperação de senha e `POST /auth/token` (JWT para clientes de API, opcional) |
| `/alunos` | Cadastro público; leitura/alteração por titular ou ADMIN; listagem ADMIN |
| `/profissionais` e `/admins` | Cadastro e gestão administrativa; criação de profissional não é pública |
| `/atendimentos` | ALUNO vê os próprios, PROFISSIONAL os vinculados à sua agenda; ADMIN consulta agenda, sem prontuário; finalização só pelo responsável |
| `/horarios` | PROFISSIONAL publica e mantém sua agenda; ADMIN pode gerenciar; conflitos de horários sobrepostos são recusados |
| `/conversas` | Apenas participantes; conversa aluno-profissional requer atendimento atual ou anterior |
| `/notificacoes` | Leitura e marcação apenas pelo destinatário; criação manual ADMIN |
| `/avisos`, `/areas` | Escrita ADMIN; avisos publicados podem ser consultados por usuários autenticados |
| `/solicitacoes` | Aluno cria/acompanha; profissional analisa somente solicitação com área explícita compatível ou atribuição existente; ADMIN não lê justificativa/anexos |
| `/prontuarios` | Somente PROFISSIONAL responsável: pacientes, histórico por aluno/atendimento, registro e correções |
| `/calendario` | Leitura autenticada; criação/edição/remoção ADMIN; bloqueia horários automaticamente |
| `/lgpd` | Exportação e pedidos do titular; `/lgpd/admin/**` somente ADMIN, inclusive `/lgpd/admin/acessos` (trilha de acesso a dados pessoais) |
| `/usuarios/{id}/foto` | Upload/remoção pelo titular; leitura autenticada |
| `/vinculos` | ADMIN: status, importação CSV, reverificação e teste de matrícula |
| `/atendimentos/{id}/falta/justificativa`, `/falta/anular` | Únicas mutações de atendimento permitidas à coordenação (gestão de faltas) |
| `/profissionais/{id}/suspender`, `/reativar`, `/senha/redefinir` (idem `/alunos`) | ADMIN: suspensão reversível, reativação e redefinição de senha |
| `/health` | Retorna somente `{"status":"UP"}`; não divulga banco, ambiente ou credenciais |

O campo `areaId` da solicitação é opcional para manter compatibilidade com telas legadas. Se ausente, o profissional não pode analisá-la até que exista atribuição autorizada; falta uma tela/fluxo de coordenação para atribuição de área.

## Perfis, banco e armazenamento

- `local`: H2 em arquivo (`data/`), sem seed e console H2 desligados por padrão. O console só é habilitado explicitamente com `PAP_H2_CONSOLE_ENABLED=true`.
- `test`: H2 em memória, isolado e recriado para testes.
- `prod`: PostgreSQL obrigatório por `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD`; não existe fallback para H2. Cookie Secure é forçado e DataLoader não executa, mesmo que a variável de seed seja indevidamente ligada.
- `PAP_DEMO_SEED` é falso por padrão e só deve ser usado em ambiente local isolado. O seed contém dados e credenciais de demonstração conhecidos.
- `PAP_UPLOAD_DIR` define o diretório de uploads; arquivos são limitados a 10 MB e PDF/JPEG/PNG são verificados por extensão, MIME declarado e assinatura básica do conteúdo. A resposta não revela caminhos locais.
- No Render, disco padrão é efêmero. Configure um Persistent Disk montado em `PAP_UPLOAD_DIR` ou integre armazenamento de objetos antes de guardar documentos reais.

O Hibernate usa `update` por padrão no perfil `prod`, sem remoção automática de colunas/dados. Ainda não há baseline nem migrations versionadas; o schema do PostgreSQL deve ser preparado/verificado antes da publicação. Isso não substitui uma estratégia Flyway/Liquibase e é um bloqueador para operação de dados sensíveis.

## Variáveis de ambiente de produção

| Nome | Obrigatoriedade | Descrição |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | sim | `prod` |
| `SPRING_DATASOURCE_URL` | sim | URL JDBC PostgreSQL |
| `SPRING_DATASOURCE_USERNAME` | sim | Usuário PostgreSQL |
| `SPRING_DATASOURCE_PASSWORD` | sim | Senha PostgreSQL |
| `RESEND_API_KEY` | para recuperação | Chave real provisionada no Resend |
| `PAP_EMAIL_FROM` | para recuperação | Remetente em domínio verificado |
| `PAP_UPLOAD_DIR` | opcional | Só para anexos antigos gravados em disco; novos anexos ficam no banco |
| `PAP_CONSENT_VERSION` | sim antes do cadastro | Versão institucionalmente aprovada do termo |
| `PAP_DDL_AUTO` | opcional | Política Hibernate; padrão `update` |
| `PAP_CLINICAL_KEY` | sim para prontuário | Frase secreta longa (32+ caracteres) usada para cifrar o registro clínico. Guarde em local seguro: sem ela os registros ficam ilegíveis |
| `PAP_VINCULO_MODO` | opcional | `auto` (padrão), `api`, `base` ou `desligado` |
| `PAP_VINCULO_API_URL` / `PAP_VINCULO_API_TOKEN` | opcional | Endpoint institucional `GET ?matricula=` que responde `{"ativo":true,"vinculo":"GRADUACAO","curso":"..."}` |
| `PAP_JWT_SECRET` | opcional | Habilita JWT para clientes de API (mínimo 32 bytes; menor impede a subida). Vazio = desabilitado |
| `PAP_JWT_EXPIRACAO_MINUTOS` | opcional | Validade do access token (padrão 15) |
| `PAP_KAFKA_ENABLED` / `PAP_KAFKA_BOOTSTRAP_SERVERS` | opcional | Evento `aluno.cadastrado` (padrão desligado; sem broker o comportamento é o anterior) |
| `PAP_LIMITE_RESPOSTA_MS` | opcional | Limite do aviso de lentidão (padrão 2000 ms) |

Nenhum segredo deve ser salvo no repositório. No Render, defina o diretório raiz como `paponline`, configure variáveis, banco, remetente verificado, disco/backups e health check `/health`. O deploy não é executado por este repositório.

## Rastreabilidade da especificação oficial

Classificação baseada no código desta revisão. **Implementado** indica comportamento observável; **Parcial** indica cobertura incompleta; **Pendente** indica ausência de evidência ou necessidade de decisão/infraestrutura.

### Requisitos funcionais

| ID | Estado | Evidência / pendência |
|---|---|---|
| RF01 | Parcial | Cadastro público de aluno e aceite persistido; vínculo ativo não é validado institucionalmente. |
| RF02 | Parcial | Login por e-mail/telefone e senha; telefone é comparado sem máscara e registros legados ambíguos são recusados. |
| RF03 | Parcial | Envio por participante; aluno e profissional também conversam com a coordenação (`/conversas/coordenacao`, `/conversas/admin/{id}`). Faltam verificações de UX. |
| RF04 | Implementado | Consulta de mensagens autorizada aos participantes. |
| RF05 | Parcial | Publicação admin gera notificações para públicos configurados; não há entrega externa. |
| RF06 | Parcial | Notificações de agendamento, lembrete e mudança de solicitação; sem garantia de entrega externa/monitorada. |
| RF07 | Parcial | Notificação de agendamento/cancelamento e solicitação por área disponível; falta fluxo completo de atribuição. |
| RF08 | Parcial | Reserva de horário publicado, bloqueio transacional e controle de faltas; regras institucionais de calendário não existem. |
| RF09 | Parcial | Telas estáticas estão incluídas; painel completo e indicadores não foram verificados como contrato de backend. |
| RF10 | Implementado | Logout invalida sessão HTTP. |
| RF11 | Parcial | Alteração de telefone via atualização de perfil; não há verificação de posse do novo telefone. |
| RF12 | Parcial | Alteração de e-mail via atualização; não há confirmação do endereço novo. |
| RF13 | Implementado | Alteração exige senha atual, valida força e recusa senha igual à atual. |
| RF14 | Implementado | Perfil com nome, e-mail e foto; foto enviada do dispositivo (`POST /usuarios/{id}/foto`, JPG/PNG/WebP até 2 MB, assinatura validada) e guardada no banco. |
| RF15 | Implementado | Alteração de nome e foto (upload, troca e remoção); o PUT de perfil não apaga mais a foto quando o campo não é enviado. |
| RF16 | Parcial | Consultas de agenda/histórico existem; painel consolidado não é endpoint dedicado. |
| RF17 | Implementado | Exclusão pelo próprio usuário (anonimização imediata) ou por pedido LGPD concluído pela coordenação; registros de atendimento preservados. |
| RF18 | Parcial | Titular/profissional responsável podem cancelar; faltas tardias são registradas como falta. |
| RF19 | Implementado | Somente profissional responsável finaliza após início agendado. |
| RF20 | Parcial | Data/hora, área, modalidade e IDs são retornados; nomes e descrição clínica completos não são. |
| RF21 | Parcial | Histórico de atendimentos por aluno/profissional com segregação. |
| RF22 | Parcial | Código enviado via Resend, hash, 15 min, tentativas, rate limit e uso único; falta segredo/dominio real configurado. |
| RF23 | Parcial | Remarcação pelo aluno com 24h e horário novo disponível; sem calendário institucional. |
| RF24 | Parcial | Solicitação e anexos (conteúdo agora guardado no banco — o disco do Render é efêmero); a área é opcional. |
| RF25 | Implementado | Aluno consulta suas solicitações e respectivos status. |
| RF26 | Parcial | Profissional analisa; atrasos são sinalizados automaticamente (RGN13). Falta fluxo de atribuição pela coordenação. |
| RF27 | Parcial | Publicar, editar e bloquear horários; datas do calendário acadêmico são recusadas e bloqueadas automaticamente. Expediente não é validado. |
| RF28 | Implementado | `RegistroAtendimento` (demanda, intervenções, evolução, encaminhamentos), cifrado com AES-256-GCM, gravado só pelo profissional responsável após REALIZADO; tela `profissional-prontuario.html`. |
| RF29 | Implementado | Histórico com prontuário por estudante (`GET /prontuarios/aluno/{id}`), restrito aos estudantes atendidos e aos registros do próprio profissional; cada consulta é auditada. |
| RF30 | Parcial | ADMIN cria/edita/desativa profissionais; governança de permissões e múltiplas áreas não concluída. |
| RF31 | Implementado | Painel, CSV e PDF (`/relatorios/relatorio.pdf`, gerador próprio sem dependências) com filtros de período, área, status e curso; somente dados agregados. |
| RF32 | Parcial | Scheduler registra falta após 24h do fim; sem justificativa/feriados ou monitoramento de execução. |
| RF33 | Implementado | Cadastro exige leitura até o fim do termo, persiste aceite, timestamp e versão; o texto público identifica claramente que é provisório e aguarda aprovação da coordenação. |
| RF34 | Parcial | Tabela persistente de auditoria registra acesso/mutação; imutabilidade não é garantida no banco contra DBA. |

### Requisitos não funcionais

| ID | Estado | Evidência / pendência |
|---|---|---|
| RNF01 | Pendente | Não foram executados testes de carga/latência nem comprovados 200 usuários e limiares. |
| RNF02 | Parcial | HTTPS depende do Render/proxy e DNS; execução local não força TLS. |
| RNF03 | Implementado | Perfis, BCrypt, sessão com 30 min, cookie HttpOnly/SameSite e Secure no perfil prod. |
| RNF04 | Parcial | Consentimento, exportação dos próprios dados (`/lgpd/meus-dados`), pedidos de acesso/correção/exclusão com prazo de 15 dias e tela da coordenação. Falta validação jurídica. |
| RNF05 | Pendente | 99% de disponibilidade e backups de 30 dias exigem configuração/contrato externo no Render/PostgreSQL. |
| RNF06 | Pendente | Não houve avaliação de usabilidade com usuários nem medição de interações. |
| RNF07 | Parcial | Paletas para protanopia, deuteranopia e tritanopia (Okabe-Ito) e modo noturno aplicados por tokens em todas as telas, foco visível e status sempre com texto. Sem auditoria formal WCAG. |
| RNF08 | Pendente | Compatibilidade de navegadores e viewport não foi testada. |
| RNF09 | Parcial | Camadas e testes foram ampliados; cobertura mínima de 60% não foi medida. |
| RNF10 | Parcial | Auditoria persistida sem expurgo automático; falta proteção imutável e política de backup/retention verificada. |
| RNF11 | Implementado | Container Linux/JVM Java 21; atende execução Linux com JVM superior ao mínimo. |

### Regras de negócio

| ID | Estado | Evidência / pendência |
|---|---|---|
| RGN01 | Implementado | Senha exige 8 caracteres, maiúscula, minúscula e número. |
| RGN02 | Parcial | `VinculoInstitucionalService`: API institucional (PAP_VINCULO_API_URL) ou base CSV importada pela coordenação; matrícula inativa/inexistente bloqueia o cadastro. Depende de a Unifor fornecer a API ou a base. |
| RGN03 | Implementado | Um atendimento `AGENDADO` por aluno e área; encerrado/cancelado libera nova reserva. |
| RGN04 | Implementado | Cancelamento/remarcação pelo aluno exigem 24h; cancelamento posterior vira falta. |
| RGN05 | Implementado | Falta registrada com ou sem justificativa (`PATCH /atendimentos/{id}/falta`); só faltas sem justificativa contam para o bloqueio de 3 no semestre. Coordenação e profissional justificam/removem justificativa (`/falta/justificativa`) e a coordenação anula faltas indevidas (`/falta/anular`). |
| RGN06 | Implementado | `/prontuarios` só aceita PROFISSIONAL (interceptor + serviço) e apenas o responsável pelo atendimento; ADMIN e aluno recebem 403. |
| RGN07 | Implementado | Cadastro exige aceite após leitura até o fim, registra data e versão e publica o texto com menção a LGPD e aprovação provisória da coordenação. |
| RGN08 | Implementado | Anonimização de cadastro e foto; agenda e prontuário preservados; a exportação informa a data mínima de retenção (5 anos após o último atendimento). Não há expurgo automático. |
| RGN09 | Implementado | Agendamento só aceita horário publicado/disponível. |
| RGN10 | Implementado | Reserva usa lock transacional; publicação de horários rejeita sobreposição sob lock do profissional. |
| RGN11 | Implementado | Telas de conversa exibem aviso de canal assíncrono e contatos CVV/SAMU. |
| RGN12 | Implementado | Conversas aluno-profissional exigem vínculo de atendimento atual ou anterior; terceiros são recusados. |
| RGN13 | Implementado | Prazo de 5 dias úteis descontando feriados/recessos; job horário sinaliza atrasos (selo na tela, notificação única ao responsável e à coordenação, alerta no painel). |
| RGN14 | Implementado | Registro clínico imutável (`@PreUpdate/@PreRemove`); correções são novos registros do tipo CORRECAO com data, autor e motivo. |
| RGN15 | Implementado | Relatórios usam contagens agregadas por status, área, período e profissional; não devolvem nem exportam dados pessoais de alunos. |
| RGN16 | Implementado | `/calendario` (leitura autenticada, edição ADMIN) com feriados 2026/2027 pré-carregados; horários nessas datas são bloqueados e não podem ser publicados/agendados. |
| RGN17 | Implementado | Cadastro de profissional não é público e serviços exigem perfil ADMIN. |
| RGN18 | Implementado | Finalização exige profissional responsável e horário de início atingido. |

## Mensageria (Kafka)

Com `PAP_KAFKA_ENABLED=true`, o cadastro de estudante publica `aluno.cadastrado` (tópico `pap.aluno.cadastrado`, chave `alunoId`, payload sem nome/e-mail/telefone) depois do commit. O consumidor do próprio monólito envia boas-vindas ao estudante e avisa a coordenação quando o vínculo ficou `PENDENTE`/`NAO_VERIFICADO`. Falhas: o cadastro não depende do broker; consumo com 3 novas tentativas, DLT `pap.aluno.cadastrado.DLT` e processamento idempotente. Detalhes em `docs/POA-MENSAGERIA-DOCKER-JWT.md`.

## Testes automatizados desta revisão

Os testes cobrem serialização sem senha, recuperação de senha (expiração, tentativas, reenvio, falha de entrega, uso único e senhas iguais/diferentes), chamada HTTP simulada do Resend, autorização/origem, participação em conversas e validação/permissão de anexos. Eles são testes locais automatizados, não um teste de integração com Render, PostgreSQL provisionado ou Resend real.
