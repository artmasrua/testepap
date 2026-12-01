# Frontend do PAP Online

Este resumo explica como a interface do PAP Online foi construída e como ela se
comunica com o backend. Foi preparado para apoiar a apresentação do projeto.

## Tecnologias e organização

O frontend usa **HTML, CSS e JavaScript**, sem framework como React ou Angular.
As páginas ficam em `paponline/src/main/resources/static/` e são servidas pelo
Spring Boot junto com a API. Por isso, o navegador acessa as telas e os
endpoints do backend na mesma origem.

As páginas são organizadas por área:

- `index.html`, `cadastro.html` e `recuperar/`: login, cadastro e recuperação de
  senha;
- `aluno/`: páginas do estudante, como início, agendamento, histórico,
  solicitações, mensagens e perfil;
- `profissional/`: agenda, solicitações, mensagens, perfil e prontuário;
- `admin/`: gestão de usuários, atendimentos, calendário, avisos, LGPD,
  mensagens e relatórios.

Os estilos comuns ficam em `css/style.css`; `css/portais.css` reúne estilos
compartilhados dos ambientes autenticados e `css/paletas.css` trata das paletas
de acessibilidade. Scripts reutilizáveis ficam em `js/`, incluindo autenticação,
chamadas HTTP, navegação, notificações, diálogos e aparência.

## Como o frontend conversa com o backend

O JavaScript envia requisições HTTP para rotas Spring MVC, como
`/auth/session`, `/alunos`, `/atendimentos`, `/conversas` e `/notificacoes`.
Os controllers recebem essas requisições e encaminham o trabalho aos services.

O helper `js/api.js` centraliza algumas operações com `fetch`, tratamento de
erros e envio de credenciais da sessão. Além dele, várias páginas fazem
requisições `fetch` diretamente para suas rotas. Como frontend e API têm a
mesma origem, não é necessário configurar um endereço de API separado para a
publicação normal.

O navegador usa a sessão HTTP: as chamadas autenticadas enviam o cookie com
`credentials: 'include'`. O backend verifica a sessão e as permissões; esconder
um botão na interface não substitui essa validação no servidor.

Fluxo simplificado:

```text
Pessoa usa uma tela HTML
        |
        v
JavaScript envia uma requisição HTTP
        |
        v
Controller Spring -> Service -> Repository -> banco
        |
        v
Resposta JSON -> JavaScript atualiza a tela
```

## Experiência e acessibilidade

As telas compartilham elementos visuais como navegação lateral, mensagens,
notificações, formulários e diálogos. A aplicação oferece tema claro/noturno e
paletas para protanopia, deuteranopia e tritanopia. O script
`aparencia-boot.js` aplica as preferências antes de a página ser desenhada,
reduzindo a mudança visual durante o carregamento. Preferências de aparência são
guardadas no `localStorage` do navegador; isso não é usado como mecanismo de
autenticação.

## O que dizer na apresentação

> “O frontend foi feito com HTML, CSS e JavaScript puro e está dentro do próprio
> projeto Spring Boot. As páginas usam `fetch` para chamar os controllers da
> API na mesma origem. A autenticação do navegador é por sessão HTTP; o backend
> valida cada operação e aplica as permissões dos perfis. Também temos estilos
> compartilhados, modo noturno e paletas para daltonismo.”

Se perguntarem por que não há React ou outro framework:

> “O escopo foi implementado como uma aplicação monolítica com páginas estáticas
> e JavaScript. Isso reduz a separação de deploy: frontend e backend são
> publicados juntos.”

## Limites importantes

- Não é uma aplicação SPA construída com React/Angular; são páginas HTML servidas
  pelo Spring Boot.
- A autenticação do frontend usa sessão HTTP, não guarda JWT no `localStorage`.
- A interface não é a fronteira de segurança: a autorização é feita no backend.
- A existência de tema e paletas não equivale a uma auditoria formal WCAG ou a
  testes de usabilidade com usuários.

## Arquivos para consultar

- `paponline/src/main/resources/static/` — páginas e recursos da interface.
- `paponline/src/main/resources/static/js/api.js` — helper compartilhado de API.
- `paponline/src/main/resources/static/js/api-config.js` — origem da API.
- `paponline/src/main/resources/static/js/auth.js` — verificação de sessão e
  navegação por perfil.
- `paponline/src/main/resources/static/js/aparencia-boot.js` — aplicação das
  preferências visuais.
