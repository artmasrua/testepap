/*
 * Aplica tema e paleta (daltonismo) ANTES da página ser desenhada, evitando o "piscar"
 * e as diferenças entre telas. Usa a mesma chave de armazenamento de ui.js:
 * pap-appearance:<perfil>:<id do usuário>, lembrando o último usuário de cada perfil.
 */
(function () {
  try {
    var p = location.pathname;
    var perfil = p.indexOf('/aluno/') >= 0 ? 'aluno'
      : p.indexOf('/profissional/') >= 0 ? 'profissional'
        : p.indexOf('/admin/') >= 0 ? 'admin' : 'public';
    var id = localStorage.getItem('pap-appearance:last:' + perfil) || 'tipo-acesso';
    var pref = JSON.parse(localStorage.getItem('pap-appearance:' + perfil + ':' + id) || 'null')
      || JSON.parse(localStorage.getItem('pap-appearance') || '{}') || {};
    var paletas = { 'default': 1, protanopia: 1, deuteranopia: 1, tritanopia: 1 };
    document.documentElement.setAttribute('data-theme', pref.theme === 'dark' ? 'dark' : 'light');
    document.documentElement.setAttribute('data-palette', paletas[pref.palette] ? pref.palette : 'default');
  } catch (e) { /* armazenamento indisponível: mantém o padrão */ }
})();
