/*
 * Caixas de diálogo do PAP Online (substituem alert/confirm/prompt do navegador).
 *
 *   PAPDialogo.alerta(mensagem, { titulo, tipo })                    -> Promise<void>
 *   PAPDialogo.confirmar(mensagem, { titulo, confirmar, cancelar, perigo }) -> Promise<boolean>
 *   PAPDialogo.perguntar(mensagem, { titulo, valor, placeholder, multilinha, exigir, confirmar }) -> Promise<string|null>
 *
 * window.alert também passa a abrir este modal (sem bloquear a página), então chamadas
 * antigas já ganham o visual do sistema, o modo noturno e as paletas de cor.
 */
(function () {
  'use strict';
  if (window.PAPDialogo) return;

  const fila = [];
  let ativo = false;

  function el(tag, classe, texto) {
    const e = document.createElement(tag);
    if (classe) e.className = classe;
    if (texto != null) e.textContent = texto;
    return e;
  }

  function abrir(cfg) {
    return new Promise(resolve => {
      fila.push({ cfg, resolve });
      if (!ativo) proximo();
    });
  }

  function proximo() {
    const item = fila.shift();
    if (!item) { ativo = false; return; }
    ativo = true;
    if (!document.body) {
      document.addEventListener('DOMContentLoaded', () => montar(item), { once: true });
    } else {
      montar(item);
    }
  }

  function montar({ cfg, resolve }) {
    const anteriorFoco = document.activeElement;
    const overlay = el('div', 'pap-dlg-overlay');
    const caixa = el('div', 'pap-dlg pap-dlg-' + (cfg.tipo || 'info'));
    caixa.setAttribute('role', cfg.modo === 'alerta' ? 'alertdialog' : 'dialog');
    caixa.setAttribute('aria-modal', 'true');
    const idTitulo = 'papDlgTitulo' + Date.now();
    caixa.setAttribute('aria-labelledby', idTitulo);

    const titulo = el('h2', 'pap-dlg-titulo', cfg.titulo || 'PAP Online');
    titulo.id = idTitulo;
    caixa.appendChild(titulo);
    String(cfg.mensagem == null ? '' : cfg.mensagem).split('\n').forEach(linha => {
      if (linha.trim()) caixa.appendChild(el('p', 'pap-dlg-texto', linha));
    });

    let campo = null;
    if (cfg.modo === 'perguntar') {
      campo = el(cfg.multilinha ? 'textarea' : 'input', 'pap-dlg-campo');
      if (!cfg.multilinha) campo.type = 'text';
      campo.value = cfg.valor || '';
      campo.placeholder = cfg.placeholder || '';
      if (cfg.maxlength) campo.maxLength = cfg.maxlength;
      campo.setAttribute('aria-label', cfg.titulo || 'Resposta');
      caixa.appendChild(campo);
    }
    const erro = el('p', 'pap-dlg-msgerro');
    erro.hidden = true;
    caixa.appendChild(erro);

    const acoes = el('div', 'pap-dlg-acoes');
    let btnCancelar = null;
    if (cfg.modo !== 'alerta') {
      btnCancelar = el('button', 'pap-dlg-btn sec', cfg.cancelar || 'Cancelar');
      btnCancelar.type = 'button';
      acoes.appendChild(btnCancelar);
    }
    const btnOk = el('button', 'pap-dlg-btn ' + (cfg.perigo ? 'perigo' : 'primario'),
      cfg.confirmar || (cfg.modo === 'alerta' ? 'Entendi' : 'Confirmar'));
    btnOk.type = 'button';
    acoes.appendChild(btnOk);
    caixa.appendChild(acoes);
    overlay.appendChild(caixa);
    document.body.appendChild(overlay);

    function fechar(valor) {
      document.removeEventListener('keydown', teclas, true);
      overlay.remove();
      if (anteriorFoco && anteriorFoco.focus) { try { anteriorFoco.focus(); } catch (_) {} }
      resolve(valor);
      proximo();
    }
    function confirmar() {
      if (cfg.modo === 'perguntar') {
        const v = campo.value.trim();
        if (cfg.exigir && !v) {
          erro.textContent = cfg.exigir === true ? 'Preencha este campo.' : cfg.exigir;
          erro.hidden = false;
          campo.focus();
          return;
        }
        if (cfg.validar) {
          const msg = cfg.validar(v);
          if (msg) { erro.textContent = msg; erro.hidden = false; campo.focus(); return; }
        }
        fechar(v);
      } else {
        fechar(cfg.modo === 'alerta' ? undefined : true);
      }
    }
    function cancelar() {
      fechar(cfg.modo === 'perguntar' ? null : (cfg.modo === 'alerta' ? undefined : false));
    }
    function teclas(e) {
      if (e.key === 'Escape') { e.preventDefault(); cancelar(); return; }
      if (e.key === 'Enter' && !(campo && campo.tagName === 'TEXTAREA') && document.activeElement !== btnCancelar) {
        e.preventDefault(); confirmar(); return;
      }
      if (e.key === 'Tab') {
        const focaveis = [...caixa.querySelectorAll('button, input, textarea')];
        const i = focaveis.indexOf(document.activeElement);
        if (e.shiftKey && i <= 0) { e.preventDefault(); focaveis[focaveis.length - 1].focus(); }
        else if (!e.shiftKey && i === focaveis.length - 1) { e.preventDefault(); focaveis[0].focus(); }
      }
    }
    btnOk.addEventListener('click', confirmar);
    if (btnCancelar) btnCancelar.addEventListener('click', cancelar);
    overlay.addEventListener('click', e => { if (e.target === overlay && cfg.modo !== 'alerta') cancelar(); });
    document.addEventListener('keydown', teclas, true);
    setTimeout(() => (campo || (cfg.perigo && btnCancelar) || btnOk).focus(), 30);
  }

  function inferirTipo(msg) {
    const t = String(msg || '').toLowerCase();
    if (/não foi possível|erro|falha|inválid|expirou/.test(t)) return 'erro';
    if (/sucesso|salv|concluíd|enviad|atualizad|registrad/.test(t)) return 'sucesso';
    return 'info';
  }

  window.PAPDialogo = {
    alerta(mensagem, opcoes) {
      const o = opcoes || {};
      const tipo = o.tipo || inferirTipo(mensagem);
      const titulos = { erro: 'Algo deu errado', sucesso: 'Pronto', info: 'Aviso', aviso: 'Atenção' };
      return abrir({ modo: 'alerta', mensagem, tipo, titulo: o.titulo || titulos[tipo] || 'Aviso', confirmar: o.confirmar });
    },
    confirmar(mensagem, opcoes) {
      const o = opcoes || {};
      return abrir(Object.assign({ modo: 'confirmar', mensagem, titulo: 'Confirmar ação', tipo: o.perigo ? 'aviso' : 'info' }, o));
    },
    perguntar(mensagem, opcoes) {
      return abrir(Object.assign({ modo: 'perguntar', mensagem, titulo: 'PAP Online' }, opcoes || {}));
    }
  };

  // Chamadas antigas a alert() passam a usar o modal do sistema.
  window.alert = function (mensagem) { window.PAPDialogo.alerta(mensagem); };
})();
