/*
 * Recursos de conta compartilhados pelas telas de perfil (aluno, profissional e coordenação):
 *  - upload de foto de perfil direto do dispositivo (RF14/RF15);
 *  - direitos do titular — acesso, correção e exclusão (LGPD art. 18 / RNF04 / RF17);
 *  - exclusão (anonimização) da própria conta respeitando a retenção legal (RGN08).
 */
(function () {
  'use strict';

  const TIPOS = {
    ACESSO: 'Acesso aos dados',
    CORRECAO: 'Correção de dados',
    EXCLUSAO: 'Exclusão de dados'
  };
  const STATUS = {
    ABERTA: 'Aberta',
    EM_ANDAMENTO: 'Em andamento',
    CONCLUIDA: 'Concluída',
    RECUSADA: 'Recusada'
  };

  let sessao = null;

  function toast(msg, tipo) {
    if (window.PAPUI && window.PAPUI.toast) window.PAPUI.toast(msg, tipo);
    else PAPDialogo.alerta(msg);
  }
  function escapeHtml(v) {
    return String(v == null ? '' : v).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
  }
  function fmtData(iso) {
    if (!iso) return '—';
    const d = new Date(iso.length === 10 ? iso + 'T00:00:00' : iso);
    return d.toLocaleDateString('pt-BR');
  }
  async function erroDe(r, padrao) {
    try { const b = await r.json(); return b.message || padrao; } catch (_) { return padrao; }
  }

  // ------------------------------------------------------------------ foto
  function avatarDoPerfil() {
    return document.getElementById('perfilAvatar') || document.getElementById('profileAvatar');
  }

  function aplicarFotoEmTodos(url) {
    const alvos = document.querySelectorAll('#perfilAvatar, #profileAvatar, #userAvatar, .portal-avatar, .pro-user .avatar');
    alvos.forEach(el => {
      if (window.PAPUI && window.PAPUI.aplicarFoto) window.PAPUI.aplicarFoto(el, url);
    });
  }

  function prepararFoto() {
    const avatar = avatarDoPerfil();
    if (!avatar) return;
    let botao = avatar.querySelector('.btn-foto');
    if (botao) {
      // Substitui o botão antigo (que só mostrava "em breve") removendo seus listeners.
      const novo = botao.cloneNode(true);
      botao.replaceWith(novo);
      botao = novo;
    } else {
      botao = document.createElement('button');
      botao.type = 'button';
      botao.className = 'btn-foto pap-btn-foto';
      botao.setAttribute('aria-label', 'Alterar foto de perfil');
      botao.title = 'Alterar foto';
      botao.textContent = '✎';
      avatar.classList.add('pap-avatar-editavel');
      avatar.appendChild(botao);
    }
    botao.setAttribute('aria-label', 'Alterar foto de perfil');

    const input = document.createElement('input');
    input.type = 'file';
    input.accept = 'image/jpeg,image/png,image/webp';
    input.hidden = true;
    input.setAttribute('aria-hidden', 'true');
    document.body.appendChild(input);

    // Mantém o botão dentro do avatar mesmo quando a página reescreve as iniciais.
    new MutationObserver(() => {
      if (!avatar.contains(botao)) avatar.appendChild(botao);
    }).observe(avatar, { childList: true });

    botao.addEventListener('click', e => {
      e.preventDefault();
      e.stopPropagation();
      abrirMenuFoto(botao, input);
    });

    input.addEventListener('change', async () => {
      const arquivo = input.files && input.files[0];
      input.value = '';
      if (!arquivo || !sessao) return;
      if (!/^image\/(jpeg|png|webp)$/.test(arquivo.type)) {
        toast('Envie uma imagem JPG, PNG ou WebP.', 'erro');
        return;
      }
      if (arquivo.size > 2 * 1024 * 1024) {
        toast('A foto deve ter no máximo 2 MB.', 'erro');
        return;
      }
      const dados = new FormData();
      dados.append('arquivo', arquivo);
      botao.disabled = true;
      try {
        const r = await fetch(`/usuarios/${sessao.id}/foto`, { method: 'POST', credentials: 'include', body: dados });
        if (!r.ok) throw new Error(await erroDe(r, 'Não foi possível enviar a foto.'));
        const { fotoUrl } = await r.json();
        sessao.fotoUrl = fotoUrl;
        aplicarFotoEmTodos(fotoUrl);
        toast('Foto de perfil atualizada.', 'sucesso');
      } catch (e) {
        toast(e.message, 'erro');
      } finally {
        botao.disabled = false;
      }
    });
  }

  function abrirMenuFoto(botao, input) {
    if (!sessao || !sessao.fotoUrl) { input.click(); return; }
    const existente = document.getElementById('papMenuFoto');
    if (existente) { existente.remove(); return; }
    const menu = document.createElement('div');
    menu.id = 'papMenuFoto';
    menu.className = 'pap-menu-foto';
    menu.setAttribute('role', 'menu');
    menu.innerHTML = '<button type="button" role="menuitem" data-acao="trocar">Enviar nova foto</button>' +
      '<button type="button" role="menuitem" data-acao="remover">Remover foto</button>';
    const ret = botao.getBoundingClientRect();
    menu.style.top = (window.scrollY + ret.bottom + 6) + 'px';
    menu.style.left = (window.scrollX + ret.left) + 'px';
    document.body.appendChild(menu);
    const fechar = () => { menu.remove(); document.removeEventListener('click', fora, true); };
    const fora = ev => { if (!menu.contains(ev.target)) fechar(); };
    setTimeout(() => document.addEventListener('click', fora, true), 0);
    menu.querySelector('[data-acao="trocar"]').addEventListener('click', () => { fechar(); input.click(); });
    menu.querySelector('[data-acao="remover"]').addEventListener('click', async () => {
      fechar();
      const r = await fetch(`/usuarios/${sessao.id}/foto`, { method: 'DELETE', credentials: 'include' });
      if (!r.ok) { toast(await erroDe(r, 'Não foi possível remover a foto.'), 'erro'); return; }
      sessao.fotoUrl = null;
      aplicarFotoEmTodos(null);
      toast('Foto removida.', 'sucesso');
    });
    menu.querySelector('button').focus();
  }

  // ------------------------------------------------------------------ LGPD
  function criarSecaoLgpd() {
    if (document.getElementById('papLgpd')) return document.getElementById('papLgpd');
    const admin = sessao && sessao.tipo === 'ADMIN';
    const secao = document.createElement('section');
    secao.id = 'papLgpd';
    secao.className = 'pap-lgpd';
    secao.setAttribute('aria-labelledby', 'papLgpdTitulo');
    secao.innerHTML = `
      <div class="pap-lgpd-head">
        <div>
          <h2 id="papLgpdTitulo">Privacidade e seus dados (LGPD)</h2>
          <p>${admin
            ? 'Consulte e baixe os dados pessoais associados à sua conta.'
            : 'Você pode consultar e corrigir seus dados pessoais (Lei nº 13.709/2018, art. 18). A coordenação responde em até 15 dias.'}</p>
        </div>
      </div>
      <div class="pap-lgpd-acoes">
        <button type="button" class="pap-lgpd-btn primario" data-lgpd-acao="baixar">↓ Baixar meus dados</button>
        ${admin ? '' : `
          <button type="button" class="pap-lgpd-btn" data-lgpd-tipo="ACESSO">Solicitar acesso completo</button>
          <button type="button" class="pap-lgpd-btn" data-lgpd-tipo="CORRECAO">Solicitar correção</button>
        `}
      </div>
      ${admin ? '' : `
        <form class="pap-lgpd-form" id="papLgpdForm" hidden novalidate>
          <label for="papLgpdDescricao" id="papLgpdRotulo">Descreva sua solicitação</label>
          <textarea id="papLgpdDescricao" maxlength="2000" rows="3"></textarea>
          <div class="pap-lgpd-form-acoes">
            <button type="button" class="pap-lgpd-btn" id="papLgpdCancelar">Cancelar</button>
            <button type="submit" class="pap-lgpd-btn primario" id="papLgpdEnviar">Enviar solicitação</button>
          </div>
        </form>
        <div class="pap-lgpd-lista" id="papLgpdLista" aria-live="polite"></div>
        <p class="pap-lgpd-nota">
          <b>Retenção legal:</b> ao excluir a conta, nome, e-mail, telefone, foto e matrícula são anonimizados na hora.
          A agenda e os registros de atendimento são preservados por no mínimo 5 anos (Resolução CFP nº 11/2018),
          sem identificação, e não são compartilhados com terceiros.
        </p>
      `}`;

    const ancora = document.querySelector('.perfil-perigo, .portal-danger-zone');
    if (ancora && ancora.parentNode) ancora.parentNode.insertBefore(secao, ancora);
    else (document.querySelector('.portal-content, .pro-content') || document.body).appendChild(secao);
    return secao;
  }

  async function carregarSolicitacoes() {
    const lista = document.getElementById('papLgpdLista');
    if (!lista) return;
    try {
      const r = await fetch('/lgpd/solicitacoes', { credentials: 'include' });
      if (!r.ok) throw new Error();
      const itens = await r.json();
      if (!itens.length) {
        lista.innerHTML = '<p class="pap-lgpd-vazio">Nenhuma solicitação registrada.</p>';
        return;
      }
      lista.innerHTML = '<h3>Minhas solicitações</h3>' + itens.map(s => `
        <article class="pap-lgpd-item">
          <div class="pap-lgpd-item-topo">
            <b>${escapeHtml(TIPOS[s.tipo] || s.tipo)}</b>
            <span class="pap-lgpd-status ${escapeHtml(s.status)}">${escapeHtml(STATUS[s.status] || s.status)}</span>
          </div>
          <small>${escapeHtml(s.protocolo)} · aberta em ${fmtData(s.criadoEm)} · resposta até ${fmtData(s.prazoResposta)}</small>
          ${s.descricao ? `<p>${escapeHtml(s.descricao)}</p>` : ''}
          ${s.resposta ? `<p class="pap-lgpd-resposta"><b>Resposta da coordenação:</b> ${escapeHtml(s.resposta)}</p>` : ''}
        </article>`).join('');
    } catch (_) {
      lista.innerHTML = '<p class="pap-lgpd-vazio">Não foi possível carregar suas solicitações.</p>';
    }
  }

  function ligarLgpd(secao) {
    let tipoAtual = null;
    const form = secao.querySelector('#papLgpdForm');
    const campo = secao.querySelector('#papLgpdDescricao');
    const rotulo = secao.querySelector('#papLgpdRotulo');

    secao.querySelector('[data-lgpd-acao="baixar"]').addEventListener('click', async () => {
      if (window.PAPUI && window.PAPUI.baixarArquivo) {
        const ok = await window.PAPUI.baixarArquivo('/lgpd/meus-dados', 'meus-dados-pap.json');
        if (ok) toast('Arquivo com seus dados gerado (formato JSON).', 'sucesso');
      } else {
        window.location.href = '/lgpd/meus-dados';
      }
    });

    if (sessao.tipo === 'ADMIN') return;

    secao.querySelectorAll('[data-lgpd-tipo]').forEach(btn => btn.addEventListener('click', () => {
      tipoAtual = btn.dataset.lgpdTipo;
      const textos = {
        ACESSO: 'Que informações você deseja receber? (opcional — ex.: cópia do prontuário com o profissional responsável)',
        CORRECAO: 'Quais dados estão incorretos e qual é o valor correto? (ex.: curso, matrícula, vínculo)'
      };
      rotulo.textContent = textos[tipoAtual];
      campo.value = '';
      form.hidden = false;
      campo.focus();
    }));

    secao.querySelector('#papLgpdCancelar').addEventListener('click', () => { form.hidden = true; tipoAtual = null; });

    form.addEventListener('submit', async e => {
      e.preventDefault();
      if (!tipoAtual) return;
      if (tipoAtual === 'CORRECAO' && !campo.value.trim()) {
        toast('Descreva quais dados precisam ser corrigidos.', 'erro');
        campo.focus();
        return;
      }
      const enviar = secao.querySelector('#papLgpdEnviar');
      enviar.disabled = true;
      try {
        const r = await fetch('/lgpd/solicitacoes', {
          method: 'POST', credentials: 'include',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ tipo: tipoAtual, descricao: campo.value })
        });
        if (!r.ok) throw new Error(await erroDe(r, 'Não foi possível registrar a solicitação.'));
        const s = await r.json();
        form.hidden = true;
        tipoAtual = null;
        toast(`Solicitação ${s.protocolo} registrada. Acompanhe o andamento aqui.`, 'sucesso');
        carregarSolicitacoes();
      } catch (err) {
        toast(err.message, 'erro');
      } finally {
        enviar.disabled = false;
      }
    });
  }

  // ------------------------------------------------------------------ exclusão da conta
  function prepararExclusao() {
    const antigo = document.getElementById('btnDesativarConta');
    if (!antigo || !sessao) return;
    if (sessao.tipo !== 'ALUNO' && sessao.tipo !== 'PROFISSIONAL') return;
    const botao = antigo.cloneNode(true);
    antigo.replaceWith(botao);
    botao.textContent = 'Excluir minha conta';

    const zona = botao.closest('.perfil-perigo, .portal-danger-zone');
    const texto = zona && zona.querySelector('p');
    const titulo = zona && zona.querySelector('b');
    if (titulo) titulo.textContent = 'Excluir minha conta';
    if (texto) {
      texto.textContent = 'Seus dados de identificação serão anonimizados imediatamente e você perderá o acesso. '
        + 'Os registros de atendimento são preservados por 5 anos, sem identificação, conforme exige o CFP. '
        + 'Esta ação não pode ser desfeita.';
    }

    botao.addEventListener('click', async () => {
      const confirmacao = await PAPDialogo.perguntar(
        'Seus dados de identificação serão anonimizados e você perderá o acesso. Esta ação não pode ser desfeita.\n' +
        'Para confirmar, digite EXCLUIR:',
        { titulo: 'Excluir minha conta', confirmar: 'Excluir definitivamente', perigo: true, placeholder: 'EXCLUIR',
          validar: v => v.toUpperCase() === 'EXCLUIR' ? null : 'Digite EXCLUIR para confirmar.' });
      if (confirmacao === null) return;
      const rota = sessao.tipo === 'ALUNO' ? `/alunos/${sessao.id}` : `/profissionais/${sessao.id}`;
      botao.disabled = true;
      try {
        const r = await fetch(rota, { method: 'DELETE', credentials: 'include' });
        if (!r.ok) throw new Error(await erroDe(r, 'Não foi possível excluir a conta.'));
        try { sessionStorage.clear(); } catch (_) {}
        await PAPDialogo.alerta('Sua conta foi excluída e seus dados de identificação foram anonimizados.',
          { titulo: 'Conta excluída', tipo: 'sucesso' });
        window.location.href = '/index.html';
      } catch (e) {
        toast(e.message, 'erro');
        botao.disabled = false;
      }
    });
  }

  async function iniciar() {
    try {
      const r = await fetch('/auth/session', { credentials: 'include' });
      if (!r.ok) return;
      sessao = await r.json();
    } catch (_) {
      return;
    }
    prepararFoto();
    if (sessao.fotoUrl) aplicarFotoEmTodos(sessao.fotoUrl);
    const secao = criarSecaoLgpd();
    ligarLgpd(secao);
    if (sessao.tipo !== 'ADMIN') carregarSolicitacoes();
    prepararExclusao();
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', iniciar);
  else iniciar();
})();
