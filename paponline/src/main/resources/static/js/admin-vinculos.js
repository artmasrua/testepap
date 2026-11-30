/* RGN02 — painel de verificação de vínculo institucional (tela de alunos da coordenação). */
(function () {
  'use strict';
  const $ = id => document.getElementById(id);
  const ROTULOS = {
    ATIVO: 'Confirmados', NAO_VERIFICADO: 'Não verificados', PENDENTE: 'Pendentes',
    INATIVO: 'Inativos', NAO_ENCONTRADO: 'Não encontrados', SEM_VERIFICACAO: 'Cadastros antigos'
  };
  function toast(m, t) { if (window.PAPUI && window.PAPUI.toast) window.PAPUI.toast(m, t); else alert(m); }
  function esc(v) { return String(v == null ? '' : v).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]); }
  async function erroDe(r, p) { try { const b = await r.json(); return b.message || p; } catch (_) { return p; } }

  async function carregarStatus() {
    if (!$('painelVinculos')) return;
    try {
      const r = await fetch('/vinculos/status', { credentials: 'include' });
      if (!r.ok) throw new Error();
      const s = await r.json();
      $('vinculoFonte').textContent = s.fonteAtual;
      $('vinculoBase').textContent = `${s.registrosNaBase} matrícula(s) na base importada · modo "${s.modo}"`;
      const linhas = Object.entries(s.alunosPorStatus || {});
      $('vinculoResumo').innerHTML = linhas.length
        ? linhas.map(([k, v]) => `<span class="pap-vinculo-status ${esc(k)}">${esc(ROTULOS[k] || k)}: <b>${v}</b></span>`).join(' ')
        : '<span>Nenhum estudante ativo.</span>';
    } catch (_) {
      $('vinculoFonte').textContent = 'Não foi possível consultar';
    }
  }

  async function importar(arquivo) {
    const dados = new FormData();
    dados.append('arquivo', arquivo);
    const r = await fetch('/vinculos/importar', { method: 'POST', credentials: 'include', body: dados });
    if (!r.ok) { toast(await erroDe(r, 'Falha ao importar a base.'), 'erro'); return; }
    const res = await r.json();
    toast(`Base importada: ${res.importados} matrícula(s), ${res.ativos} ativa(s)` +
      (res.linhasIgnoradas ? `, ${res.linhasIgnoradas} linha(s) ignorada(s).` : '.'), 'sucesso');
    carregarStatus();
  }

  async function reverificar() {
    if (!(await PAPDialogo.confirmar('O vínculo de todos os estudantes ativos será conferido de novo com a fonte institucional atual.',
        { titulo: 'Reverificar vínculos', confirmar: 'Reverificar' }))) return;
    const btn = $('btnReverificar');
    btn.disabled = true;
    try {
      const r = await fetch('/vinculos/reverificar', { method: 'POST', credentials: 'include' });
      if (!r.ok) throw new Error(await erroDe(r, 'Falha ao reverificar.'));
      const res = await r.json();
      toast('Reverificação concluída: ' + Object.entries(res).map(([k, v]) => `${ROTULOS[k] || k}: ${v}`).join(', '), 'sucesso');
      carregarStatus();
    } catch (e) {
      toast(e.message, 'erro');
    } finally {
      btn.disabled = false;
    }
  }

  async function testar(e) {
    e.preventDefault();
    const matricula = $('testeMatricula').value.trim();
    if (!matricula) return;
    const r = await fetch('/vinculos/verificar?matricula=' + encodeURIComponent(matricula), { credentials: 'include' });
    if (!r.ok) { $('resultadoTeste').textContent = await erroDe(r, 'Falha na consulta.'); return; }
    const res = await r.json();
    $('resultadoTeste').textContent = `${ROTULOS[res.status] || res.status} — ${res.mensagem || ''}`;
  }

  document.addEventListener('DOMContentLoaded', () => {
    if (!$('painelVinculos')) return;
    $('arquivoVinculos').addEventListener('change', e => {
      const f = e.target.files && e.target.files[0];
      e.target.value = '';
      if (f) importar(f);
    });
    $('btnReverificar').addEventListener('click', reverificar);
    $('formTestarVinculo').addEventListener('submit', testar);
    carregarStatus();
  });
})();
