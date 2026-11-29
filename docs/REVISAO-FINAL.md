# Revisão final — PAP Online (entrega do semestre)

Este documento resume as mudanças da revisão final, onde cada uma aparece no sistema e como demonstrar. Detalhes técnicos e rastreabilidade estão em `paponline/CONTRATO-BACKEND.md`.

## Antes de subir no Render

1. Crie a variável **`PAP_CLINICAL_KEY`** com uma frase longa e aleatória (ex.: 40+ caracteres). Ela cifra o prontuário.
   - Sem ela, em produção, a tela de prontuário avisa que o registro clínico está indisponível.
   - **Não troque nem perca essa chave**: registros gravados com uma chave não podem ser lidos com outra.
2. `PAP_UPLOAD_DIR` deixou de ser obrigatória: anexos e fotos agora ficam no PostgreSQL.
3. Rode `./gradlew clean test bootJar` (ou deixe o CI do GitHub rodar) antes do deploy.
4. O Hibernate (`ddl-auto: update`) cria sozinho as tabelas novas: `registros_atendimento`, `calendario_academico`, `solicitacoes_lgpd`, `fotos_perfil`, `vinculos_institucionais`, `anexos_conteudo` e as colunas novas de `aluno` e `solicitacoes_adaptacao`.

## Correções do print do WhatsApp

| Problema | Causa | Correção |
| --- | --- | --- |
| Arquivos baixavam vazios ("O arquivo não estava disponível no site") | Os anexos eram gravados no disco do Render, que é apagado a cada deploy/reinício | Conteúdo dos anexos guardado no banco (`AnexoConteudo`). O download agora é feito por JavaScript e, se algo falhar, mostra a mensagem do servidor em vez de baixar um arquivo vazio. Anexos enviados **antes** desta versão já foram perdidos pelo Render: o sistema explica isso e o aluno pode anexar de novo |
| "O profissional não atende na área selecionada" mesmo com área e profissional certos | A tela filtrava profissionais pelo **cargo** ("Psicóloga e Psicopedagoga"), mas o backend só aceitava a **área principal** (`areaId`). A tela de cadastro da coordenação também não enviava `areaId` | Regra única no backend e no frontend (`AreaProfissionalRegra` / `profissionais-filter.js`): atende se a área for a principal **ou** se o cargo a mencionar. Cadastro e edição deduzem a área pelo cargo, e cadastros antigos sem área são corrigidos na inicialização |
| "Nova conversa" sem profissionais | A regra RGN12 só libera chat com quem já tem atendimento — e como o agendamento falhava, a lista ficava vazia | Com o agendamento corrigido, os profissionais aparecem. O modal agora explica a regra, leva para "Agendar" e oferece sempre a **Coordenação do PAP**. A tela de mensagens da coordenação, que chamava rotas inexistentes, também foi corrigida |

## Itens da revisão

1. **Registro clínico do atendimento (RF28)** — `Profissional > Prontuários` ou botão "Registro clínico" na agenda depois de finalizar. Campos: demanda, intervenções, evolução e encaminhamentos. Conteúdo cifrado (AES-256-GCM), ligado ao estudante e ao profissional, auditado. Registro imutável; correções viram novos registros com data, autor e motivo (RGN14).
2. **Histórico com prontuário (RF29)** — mesma tela: lista de estudantes sob responsabilidade, linha do tempo de atendimentos com os registros. Coordenação e estudante recebem 403 (RGN06).
3. **Relatórios em PDF (RF31)** — `Coordenação > Relatórios`: novos filtros **Status** e **Curso** e botão **Exportar PDF** (gerador próprio, sem bibliotecas externas). CSV e painel usam os mesmos filtros.
4. **Foto de perfil** — botão ✎ no avatar da tela de perfil (aluno, profissional e coordenação): enviar, trocar ou remover (JPG/PNG/WebP até 2 MB). A foto aparece também no topo das telas.
5. **LGPD (RNF04/RF17)** — seção "Privacidade e seus dados" no perfil: baixar os próprios dados (JSON), pedir acesso, correção ou exclusão, acompanhar a resposta. A coordenação responde em `Coordenação > LGPD` (prazo de 15 dias, alerta de vencido). Concluir uma exclusão anonimiza a conta; agenda e prontuário ficam preservados por 5 anos (RGN08). O botão "Desativar conta", que antes só mostrava um aviso, agora exclui de fato (com confirmação).
6. **Calendário acadêmico (RGN16)** — `Coordenação > Calendário`. Já vem com os feriados nacionais, do Ceará e de Fortaleza de 2026 e 2027, mais Carnaval e recesso de fim de ano. Ao cadastrar uma data, os horários livres são bloqueados na hora; horários nessas datas não podem ser publicados nem agendados. **Confiram os recessos com o calendário oficial da Unifor.**
7. **Solicitações atrasadas (RGN13)** — o prazo de 5 dias úteis desconta feriados/recessos. A cada hora o sistema verifica atrasos: selo "⚠ Atrasada" e filtro na tela do profissional, aviso para o estudante, notificação única ao responsável e à coordenação, e alerta no painel da coordenação.
8. **Vínculo com a Unifor (RGN02)** — a Unifor não tem API pública, então a integração ficou **preparada**: se `PAP_VINCULO_API_URL` for configurada, o cadastro consulta a API; sem API, a coordenação importa a base de matrículas ativas (CSV) em `Coordenação > Alunos`. Matrícula inativa ou inexistente bloqueia o cadastro. Sem nenhuma fonte, o cadastro fica marcado como "não verificado". Exemplo de arquivo: `docs/exemplo-base-vinculos.csv`.
9. **Modo daltônico** — as cores eram fixas em cada página, então a paleta só mudava alguns botões e não combinava com o modo noturno. Agora ~1.150 cores fixas viraram variáveis (`css/paletas.css`), com paletas Okabe-Ito para protanopia, deuteranopia e tritanopia, nos modos claro e noturno, aplicadas antes da página aparecer (sem "piscar"). Os status sempre trazem texto além da cor.

## Roteiro rápido de demonstração

1. **Aluno**: agendar com "Profissional1" em Psicopedagogia (antes dava erro) → Mensagens > Nova conversa (profissional e coordenação aparecem) → Perfil: trocar a foto, mudar a paleta para Deuteranopia e o modo noturno, baixar meus dados.
2. **Profissional**: Agenda → finalizar → "Registrar agora?" → preencher o prontuário → adicionar correção → Solicitações: filtro "Atrasadas".
3. **Coordenação**: Painel (alerta de atrasos) → Relatórios: filtrar por curso e exportar PDF → Calendário: adicionar recesso e ver os horários bloqueados → LGPD: responder pedido → Alunos: importar `exemplo-base-vinculos.csv` e testar a matrícula `2101234` (inativa).

## Testes adicionados

`AreaProfissionalRegraTest`, `CriptografiaClinicaTest`, `PdfDocumentoTest`, `PrazoSolicitacaoTest`, `RegistroAtendimentoServiceTest`, novos casos em `AuthorizationInterceptorTest` e `RelatorioServiceTest`; testes existentes ajustados aos novos construtores. Teste de frontend: `profissionais-filter.test.js` cobre a nova regra de área.

## O que ainda depende de terceiros

- **API ou base oficial de matrículas da Unifor** para a verificação de vínculo ficar completa.
- **Calendário acadêmico oficial** para conferir os recessos pré-carregados.
- **Validação jurídica** do termo de consentimento e dos textos de LGPD.
