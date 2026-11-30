/*
 * Aplica tema (claro/noturno) e paleta (daltonismo) ANTES da página ser desenhada.
 * Mesma regra de leitura de ui.js (window.PAPAparencia), para que todas as telas —
 * inclusive login e cadastro — mostrem sempre a mesma aparência, sem "piscar".
 *
 * Chaves (localStorage):
 *   pap-aparencia:usuario:<id>   preferência de cada usuário neste dispositivo
 *   pap-aparencia:ultimo-usuario último usuário identificado neste dispositivo
 *   pap-aparencia:dispositivo    última aparência aplicada (telas públicas)
 */
(function () {
  var PALETAS = { 'default': 1, protanopia: 1, deuteranopia: 1, tritanopia: 1 };

  function ler(chave) {
    try { return JSON.parse(localStorage.getItem(chave) || 'null'); } catch (e) { return null; }
  }

  function preferenciaDoUsuario(id) {
    if (!id) return null;
    var pref = ler('pap-aparencia:usuario:' + id);
    if (pref) return pref;
    // Migração do formato antigo (uma chave por perfil).
    var antigos = ['aluno', 'profissional', 'admin', 'public'];
    for (var i = 0; i < antigos.length; i++) {
      pref = ler('pap-appearance:' + antigos[i] + ':' + id);
      if (pref) return pref;
    }
    return null;
  }

  function ler_preferencias(id) {
    var usuario = id;
    if (!usuario) {
      try { usuario = localStorage.getItem('pap-aparencia:ultimo-usuario'); } catch (e) { usuario = null; }
    }
    return preferenciaDoUsuario(usuario) || ler('pap-aparencia:dispositivo') || ler('pap-appearance') || {};
  }

  function aplicar(pref) {
    pref = pref || {};
    var raiz = document.documentElement;
    raiz.setAttribute('data-theme', pref.theme === 'dark' ? 'dark' : 'light');
    raiz.setAttribute('data-palette', PALETAS[pref.palette] ? pref.palette : 'default');
  }

  window.PAPAparencia = { ler: ler_preferencias, aplicar: aplicar };
  aplicar(ler_preferencias(null));
})();
