/*
 * "Ver todos os comunicados": abre um painel com todos os avisos institucionais publicados,
 * com busca, filtro por categoria e texto completo. Usado nos painéis iniciais.
 *   PAPAvisos.abrir(avisos)   avisos = lista vinda de GET /avisos
 */
(function () {
  'use strict';
  const ROTULOS = { EVENTO: 'Evento', CAMPANHA: 'Campanha', AVISO: 'Aviso', MANUTENCAO: 'Manutenção',
    REUNIAO: 'Reunião', CAPACITACAO: 'Capacitação' };

  function esc(v) {
    return String(v == null ? '' : v).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
  }
  function data(iso) {
    if (!iso) return '';
    return new Date(iso).toLocaleDateString('pt-BR', { day: '2-digit', month: 'short', year: 'numeric' });
  }
  function normalizar(t) {
    return String(t || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  }

  function publicados(lista) {
    return (lista || []).filter(a => !a.status || a.status === 'PUBLICADO')
      .sort((a, b) => (b.destaque === true) - (a.destaque === true)
        || new Date(b.publicadoEm || b.criadoEm) - new Date(a.publicadoEm || a.criadoEm));
  }

  function abrir(lista, focarId) {
    const avisos = publicados(lista);
    const categorias = [...new Set(avisos.map(a => a.categoria || 'AVISO'))];
    let filtro = 'TODOS';
    let busca = '';
    const anterior = document.activeElement;

    const overlay = document.createElement('div');
    overlay.className = 'pap-av-overlay';
    overlay.innerHTML = `
      <section class="pap-av" role="dialog" aria-modal="true" aria-labelledby="papAvTitulo">
        <header class="pap-av-head">
          <div>
            <h2 id="papAvTitulo">Comunicados institucionais</h2>
            <p>${avisos.length} comunicado${avisos.length === 1 ? '' : 's'} publicado${avisos.length === 1 ? '' : 's'} pela equipe PAP</p>
          </div>
          <button type="button" class="pap-av-fechar" aria-label="Fechar">×</button>
        </header>
        <div class="pap-av-ferramentas">
          <input type="search" class="pap-av-busca" placeholder="Buscar comunicado…" aria-label="Buscar comunicado">
          <div class="pap-av-chips" role="group" aria-label="Filtrar por categoria">
            <button type="button" class="pap-av-chip ativo" data-cat="TODOS">Todos</button>
            ${categorias.map(c => `<button type="button" class="pap-av-chip" data-cat="${esc(c)}">${esc(ROTULOS[c] || c)}</button>`).join('')}
          </div>
        </div>
        <div class="pap-av-lista" data-lista></div>
      </section>`;
    document.body.appendChild(overlay);

    const listaEl = overlay.querySelector('[data-lista]');
    function render() {
      const termo = normalizar(busca);
      const itens = avisos.filter(a => (filtro === 'TODOS' || (a.categoria || 'AVISO') === filtro)
        && (!termo || normalizar(a.titulo + ' ' + a.conteudo).includes(termo)));
      if (!itens.length) {
        listaEl.innerHTML = '<p class="pap-av-vazio">Nenhum comunicado encontrado.</p>';
        return;
      }
      listaEl.innerHTML = itens.map(a => `
        <details class="pap-av-item${a.destaque ? ' destaque' : ''}" ${a.id === focarId || itens.length === 1 ? 'open' : ''}>
          <summary>
            <span class="pap-av-cat">${esc(ROTULOS[a.categoria] || a.categoria || 'Aviso')}${a.destaque ? ' · destaque' : ''}</span>
            <b>${esc(a.titulo)}</b>
            <time>${data(a.publicadoEm || a.criadoEm)}</time>
          </summary>
          <div class="pap-av-texto">${esc(a.conteudo).replace(/\n/g, '<br>')}</div>
        </details>`).join('');
    }
    function fechar() {
      overlay.remove();
      document.removeEventListener('keydown', tecla, true);
      if (anterior && anterior.focus) anterior.focus();
    }
    function tecla(e) { if (e.key === 'Escape') { e.preventDefault(); fechar(); } }

    overlay.querySelector('.pap-av-fechar').addEventListener('click', fechar);
    overlay.addEventListener('click', e => { if (e.target === overlay) fechar(); });
    document.addEventListener('keydown', tecla, true);
    overlay.querySelector('.pap-av-busca').addEventListener('input', e => { busca = e.target.value; render(); });
    overlay.querySelectorAll('.pap-av-chip').forEach(chip => chip.addEventListener('click', () => {
      filtro = chip.dataset.cat;
      overlay.querySelectorAll('.pap-av-chip').forEach(c => c.classList.toggle('ativo', c === chip));
      render();
    }));
    render();
    setTimeout(() => overlay.querySelector('.pap-av-busca').focus(), 30);
  }

  /** Acrescenta o botão "Ver todos" ao cabeçalho de um painel de avisos. */
  function ligarBotao(cabecalho, obterAvisos) {
    if (!cabecalho || cabecalho.querySelector('.pap-av-ver-todos')) return null;
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'pap-av-ver-todos';
    btn.textContent = 'Ver todos';
    btn.addEventListener('click', () => abrir(obterAvisos()));
    cabecalho.appendChild(btn);
    return btn;
  }

  window.PAPAvisos = { abrir, ligarBotao, publicados };
})();
