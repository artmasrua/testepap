(function (root) {
  'use strict';

  function normalizarTexto(valor) {
    return String(valor || '')
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/\s+/g, ' ')
      .trim()
      .toUpperCase();
  }

  function especialidadesProfissional(profissional) {
    const cargo = normalizarTexto(profissional && profissional.cargo);
    const especialidades = [];

    if (/(^|[^A-Z])PSICOPEDAGOG(I|IA|ICO|ICA|ICOS|ICAS|O|A)?/.test(cargo)
      || cargo.includes('PSICOPEDAGOG')) especialidades.push('PSICOPEDAGOGIA');
    if (/(^|[^A-Z])PSICOLOG(IA|O|A|OS|AS)?/.test(cargo)
      || cargo.includes('PSICOLOG')) especialidades.push('PSICOLOGIA');

    return especialidades;
  }

  // Radical usado para casar o nome da área com o cargo do profissional.
  // Ex.: PSICOLOGIA -> PSICOLOG (casa "Psicóloga", "Psicólogo");
  //      PSICOPEDAGOGIA -> PSICOPEDAGOG (casa "Psicopedagoga").
  function radicalArea(especialidade) {
    const nome = normalizarTexto(especialidade);
    if (nome.length > 6 && nome.endsWith('IA')) return nome.slice(0, -2);
    if (nome.length > 6 && /[AO]$/.test(nome)) return nome.slice(0, -1);
    return nome;
  }

  /**
   * Mesma regra aplicada no backend (AreaProfissionalRegra.java):
   * o profissional atende a área se ela for a área principal cadastrada
   * (areaId) OU se o cargo mencionar a área (ex.: "Psicóloga e Psicopedagoga").
   */
  function profissionalAtendeEspecialidade(profissional, especialidade, areaId) {
    if (!profissional || profissional.ativo === false) return false;

    if (areaId != null && profissional.areaId != null
      && Number(profissional.areaId) === Number(areaId)) return true;

    const especialidadeNormalizada = normalizarTexto(especialidade);
    if (!especialidadeNormalizada) return false;
    const cargo = normalizarTexto(profissional.cargo);

    if (especialidadeNormalizada === 'PSICOLOGIA' || especialidadeNormalizada === 'PSICOPEDAGOGIA') {
      return especialidadesProfissional(profissional).includes(especialidadeNormalizada);
    }
    const radical = radicalArea(especialidadeNormalizada);
    return radical.length >= 4 && cargo.includes(radical);
  }

  function filtrarProfissionais(profissionais, especialidade, areaId) {
    if (!Array.isArray(profissionais)) return [];
    return profissionais.filter(profissional =>
      profissionalAtendeEspecialidade(profissional, especialidade, areaId));
  }

  const api = {
    normalizarTexto,
    radicalArea,
    especialidadesProfissional,
    profissionalAtendeEspecialidade,
    filtrarProfissionais
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  root.PAPProfissionaisFiltro = api;
})(typeof window !== 'undefined' ? window : globalThis);
