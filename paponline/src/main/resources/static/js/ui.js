(function () {
  'use strict';

  if (window.__PAP_UI_INITIALIZED__) return;
  window.__PAP_UI_INITIALIZED__ = true;

  const LEGACY_STORAGE_KEY = 'pap-appearance';
  const palettes = {
    default: { label: 'Padrão', protanopia: false, deuteranopia: false, tritanopia: false },
    protanopia: { label: 'Protanopia (dificuldade com vermelho)', protanopia: true, deuteranopia: false, tritanopia: false },
    deuteranopia: { label: 'Deuteranopia (dificuldade com verde)', protanopia: false, deuteranopia: true, tritanopia: false },
    tritanopia: { label: 'Tritanopia (dificuldade com azul/amarelo)', protanopia: false, deuteranopia: false, tritanopia: true }
  };

  function getRole() {
    if (location.pathname.includes('/aluno/')) return 'aluno';
    if (location.pathname.includes('/profissional/')) return 'profissional';
    if (location.pathname.includes('/admin/')) return 'admin';
    try {
      return sessionStorage.getItem('PAP_PREVIEW_ROLE') || 'public';
    } catch (_) {
      return 'public';
    }
  }

  // Aparência é uma preferência do USUÁRIO neste dispositivo (não mais uma por perfil/tela),
  // lida pela mesma regra de aparencia-boot.js. Antes, cada perfil e a tela de login tinham
  // chaves diferentes, e o tema mudava "sozinho" ao navegar ou antes da sessão carregar.
  let preferenceIdentity = null;

  function lerChave(chave) {
    try { return JSON.parse(localStorage.getItem(chave) || 'null'); } catch (_) { return null; }
  }

  function readPreferences() {
    if (window.PAPAparencia) return window.PAPAparencia.ler(preferenceIdentity) || {};
    return lerChave(`pap-aparencia:usuario:${preferenceIdentity}`) || lerChave('pap-aparencia:dispositivo')
      || lerChave(LEGACY_STORAGE_KEY) || {};
  }

  function savePreferences(preferences) {
    try {
      if (preferenceIdentity) {
        localStorage.setItem(`pap-aparencia:usuario:${preferenceIdentity}`, JSON.stringify(preferences));
      }
      localStorage.setItem('pap-aparencia:dispositivo', JSON.stringify(preferences));
    } catch (_) {}
  }

  function applyPreferences(preferences) {
    const root = document.documentElement;
    root.dataset.theme = preferences.theme === 'dark' ? 'dark' : 'light';
    root.dataset.palette = palettes[preferences.palette] ? preferences.palette : 'default';
  }

  applyPreferences(readPreferences());

  const icons = {
    '⌂': '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/></svg>',
    '✉': '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 5h18v14H3zM3 6l9 7 9-7"/></svg>',
    '↪': '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 7V4l8 8-8 8v-3H4v-10zM20 5v14"/></svg>',
    '⚙': '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8Zm8 4 2 1-2 3-2-1a8 8 0 0 1-2 1v2h-4v-2a8 8 0 0 1-2-1l-2 1-2-3 2-1a8 8 0 0 1 0-2L4 9l2-3 2 1a8 8 0 0 1 2-1V4h4v2a8 8 0 0 1 2 1l2-1 2 3-2 1a8 8 0 0 1 0 2Z"/></svg>',
    '♙': '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="3"/><path d="M5 20c.5-4 3-6 7-6s6.5 2 7 6"/></svg>',
    '▦': '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="18" height="16" rx="2"/><path d="M7 3v4M17 3v4M3 10h18"/></svg>',
    '▣': '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="18" height="16" rx="2"/><path d="M7 3v4M17 3v4M3 10h18"/></svg>',
    '▤': '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 3h9l4 4v14H6zM15 3v5h5M9 12h7M9 16h7"/></svg>',
    '▢': '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 4h16v12H8l-4 4z"/></svg>',
    '♢': '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M18 16H6l1.5-2V10a4.5 4.5 0 0 1 9 0v4zM10 19h4M12 3v2"/></svg>'
  };

  function updatePasswordButton(button, input) {
    const visible = input.type === 'text';
    button.setAttribute('aria-label', visible ? 'Ocultar senha' : 'Mostrar senha');
    button.setAttribute('aria-pressed', String(visible));
    button.innerHTML = visible
      ? '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2.5 12S6 5 12 5s9.5 7 9.5 7-3.5 7-9.5 7-9.5-7-9.5-7Zm9.5-3a3 3 0 1 0 0 6 3 3 0 0 0 0-6Z"/></svg>'
      : '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 3l18 18M10.6 10.6a2 2 0 0 0 2.8 2.8M9.9 5.2A10.7 10.7 0 0 0 3 12s3 6 9 6a9.7 9.7 0 0 0 4.1-.9M14.1 5.2A10.7 10.7 0 0 1 21 12s-3 6-9 6"/></svg>';
  }

  function createAppearanceControls() {
    const container = document.querySelector('[data-appearance-section]');
    if (!container) return;
    let wrapper = container.querySelector('.appearance-controls');
    if (!wrapper) {
      wrapper = document.createElement('div');
      wrapper.className = 'appearance-controls';
      wrapper.setAttribute('role', 'group');
      wrapper.setAttribute('aria-label', 'Preferências de aparência');
      wrapper.innerHTML =
        '<button type="button" class="appearance-theme" aria-label="Alternar modo noturno"></button>' +
        '<label for="appearance-palette">Paleta de cores</label>' +
        '<select id="appearance-palette" class="appearance-palette" aria-label="Paleta de cores">' +
        Object.entries(palettes).map(([value, item]) => `<option value="${value}">${item.label}</option>`).join('') +
        '</select>';
      container.append(wrapper);
    }
    return wrapper;
  }

  function refreshAppearanceControls(wrapper) {
    if (!wrapper) return;
    const preferences = readPreferences();
    const themeButton = wrapper.querySelector('.appearance-theme');
    const paletteSelect = wrapper.querySelector('.appearance-palette');
    applyPreferences(preferences);
    themeButton.textContent = document.documentElement.dataset.theme === 'dark' ? 'Modo claro' : 'Modo noturno';
    themeButton.setAttribute('aria-pressed', String(document.documentElement.dataset.theme === 'dark'));
    paletteSelect.value = document.documentElement.dataset.palette;
  }

  function bindAppearanceListeners(wrapper) {
    if (!wrapper) return;
    const themeButton = wrapper.querySelector('.appearance-theme');
    const paletteSelect = wrapper.querySelector('.appearance-palette');
    if (wrapper.dataset.listenersBound === 'true') return;
    wrapper.dataset.listenersBound = 'true';

    themeButton.addEventListener('click', () => {
      const current = readPreferences();
      current.theme = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
      savePreferences(current);
      refreshAppearanceControls(wrapper);
    });
    paletteSelect.addEventListener('change', () => {
      const current = readPreferences();
      current.palette = paletteSelect.value;
      savePreferences(current);
      refreshAppearanceControls(wrapper);
    });
  }

  function setupAppearance() {
    const wrapper = createAppearanceControls();
    if (!wrapper) return;
    bindAppearanceListeners(wrapper);
    refreshAppearanceControls(wrapper);
    return wrapper;
  }

  function initialize() {
    document.querySelectorAll('[data-toggle]').forEach(button => {
      const input = document.getElementById(button.dataset.toggle);
      if (!input) return;
      updatePasswordButton(button, input);
      button.addEventListener('click', () => {
        input.type = input.type === 'password' ? 'text' : 'password';
        updatePasswordButton(button, input);
      });
    });
    const navIcons = {
      home: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/></svg>',
      calendar: '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="18" height="16" rx="2"/><path d="M7 3v4M17 3v4M3 10h18"/></svg>',
      document: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 3h9l4 4v14H6zM15 3v5h5M9 12h7M9 16h7"/></svg>',
      message: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 4h16v12H8l-4 4z"/></svg>',
      history: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5M12 7v5l3 2"/></svg>',
      user: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="3"/><path d="M5 20c.5-4 3-6 7-6s6.5 2 7 6"/></svg>',
      logout: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 4H4v16h6M14 8l4 4-4 4M18 12H8"/></svg>',
      bell: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M18 16H6l1.5-2V10a4.5 4.5 0 0 1 9 0v4zM10 19h4M12 3v2"/></svg>',
      settings: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8Zm8 4 2 1-2 3-2-1a8 8 0 0 1-2 1v2h-4v-2a8 8 0 0 1-2-1l-2 1-2-3 2-1a8 8 0 0 1 0-2L4 9l2-3 2 1a8 8 0 0 1 2-1V4h4v2a8 8 0 0 1 2 1l2-1 2 3-2 1a8 8 0 0 1 0 2Z"/></svg>'
    };

    document.querySelectorAll('.portal-nav-link, .side-link, .portal-exit, .exit-link').forEach(link => {
      const explicitIcon = link.querySelector('[data-icon]');
      let type = explicitIcon?.dataset.icon;
      if (!type) {
        const href = String(link.getAttribute('href') || '').toLowerCase();
        const label = String(link.textContent || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
        if (link.matches('.portal-exit, .exit-link') || label.includes('sair')) type = 'logout';
        else if (href.includes('inicial')) type = 'home';
        else if (href.includes('agenda') || href.includes('agendar')) type = 'calendar';
        else if (href.includes('adapt') || href.includes('solicit')) type = 'document';
        else if (href.includes('mensagem')) type = 'message';
        else if (href.includes('histor')) type = 'history';
        else if (href.includes('perfil')) type = 'user';
        else if (href.includes('relatorio')) type = 'history';
        else if (href.includes('profissionais') || href.includes('alunos') || href.includes('notific')) type = 'document';
      }
      const iconElement = explicitIcon || link.querySelector('.portal-nav-icon, .nav-ico');
      if (iconElement && type && navIcons[type]) {
        iconElement.innerHTML = navIcons[type];
        iconElement.setAttribute('aria-hidden', 'true');
      }
    });
    document.querySelectorAll('.portal-notification, .bell').forEach(button => {
      const badge = button.querySelector('i');
      button.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M18 16H6l1.5-2V10a4.5 4.5 0 0 1 9 0v4zM10 19h4M12 3v2"/></svg>';
      if (badge) button.appendChild(badge);
    });
    setupAppearance();
    resolveIdentity();
  }

  // Foto de perfil: aplicada como fundo para não ser apagada quando a tela
  // reescreve as iniciais (textContent) do avatar.
  function aplicarFoto(el, url) {
    if (!el) return;
    if (url) {
      el.style.backgroundImage = 'url("' + String(url).replace(/["\\]/g, '') + '")';
      el.classList.add('pap-com-foto');
    } else {
      el.style.backgroundImage = '';
      el.classList.remove('pap-com-foto');
    }
  }

  async function resolveIdentity() {
    if (window.PAPApi && window.PAPApi.auth) {
      try {
        const identity = await window.PAPApi.auth.session();
        const stableId = identity?.id;
        if (stableId) {
          preferenceIdentity = String(stableId);
          try { localStorage.setItem('pap-aparencia:ultimo-usuario', preferenceIdentity); } catch (_) {}
        }
        if (identity && identity.fotoUrl) {
          document.querySelectorAll('#userAvatar, .portal-avatar, .pro-user .avatar, #perfilAvatar, #profileAvatar')
            .forEach(el => aplicarFoto(el, identity.fotoUrl));
        }
      } catch (_) {}
    }
    const atuais = readPreferences();
    applyPreferences(atuais);
    // Mantém login/cadastro com a mesma aparência do último usuário.
    try { localStorage.setItem('pap-aparencia:dispositivo', JSON.stringify(atuais)); } catch (_) {}
    const wrapper = document.querySelector('[data-appearance-section] .appearance-controls');
    refreshAppearanceControls(wrapper);
  }


  // ---------------------------------------------------------------
  // Avisos rápidos (toast) reutilizáveis por todas as telas
  // ---------------------------------------------------------------
  function toast(mensagem, tipo) {
    let area = document.getElementById('pap-toast-area');
    if (!area) {
      area = document.createElement('div');
      area.id = 'pap-toast-area';
      area.className = 'pap-toast-area';
      area.setAttribute('role', 'status');
      area.setAttribute('aria-live', 'polite');
      document.body.appendChild(area);
    }
    const item = document.createElement('div');
    item.className = 'pap-toast pap-toast-' + (tipo || 'info');
    item.textContent = mensagem;
    area.appendChild(item);
    setTimeout(() => item.classList.add('saindo'), 5200);
    setTimeout(() => item.remove(), 5600);
  }

  // ---------------------------------------------------------------
  // Download seguro de anexos: em vez de deixar o navegador abrir um
  // link que pode responder 404/410 (o Chrome mostra "arquivo não
  // disponível no site" e salva um arquivo vazio), baixamos via fetch
  // e mostramos a mensagem do servidor quando algo dá errado.
  // ---------------------------------------------------------------
  const ROTA_ANEXO = /\/solicitacoes\/\d+\/anexos\/\d+(?:$|\?)/;

  async function baixarArquivo(url, nomeSugerido) {
    try {
      const r = await fetch(url, { credentials: 'include' });
      if (!r.ok) {
        let msg = 'Não foi possível baixar o arquivo.';
        try { const corpo = await r.json(); if (corpo && corpo.message) msg = corpo.message; } catch (_) {}
        if (r.status === 401) msg = 'Sua sessão expirou. Entre novamente no PAP Online.';
        toast(msg, 'erro');
        return false;
      }
      const blob = await r.blob();
      let nome = nomeSugerido || 'arquivo';
      const disp = r.headers.get('Content-Disposition') || '';
      const m = /filename\*=UTF-8''([^;]+)/i.exec(disp) || /filename="?([^";]+)"?/i.exec(disp);
      if (m) { try { nome = decodeURIComponent(m[1]); } catch (_) { nome = m[1]; } }
      const objUrl = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = objUrl;
      a.download = nome;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(objUrl), 4000);
      return true;
    } catch (_) {
      toast('Falha de conexão ao baixar o arquivo. Tente novamente.', 'erro');
      return false;
    }
  }

  document.addEventListener('click', event => {
    const link = event.target.closest && event.target.closest('a[href]');
    if (!link) return;
    const href = link.getAttribute('href') || '';
    if (!ROTA_ANEXO.test(href) && !link.hasAttribute('data-download-seguro')) return;
    event.preventDefault();
    baixarArquivo(href, link.getAttribute('download') || '');
  });

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', initialize);
  else initialize();

  window.PAPUI = { applyPreferences, updatePasswordButton, toast, baixarArquivo, aplicarFoto };
})();
