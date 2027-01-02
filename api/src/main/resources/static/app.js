'use strict';
// Sem innerHTML nem eventos no HTML: protege contra XSS e respeita a política de segurança.
const $ = s => document.querySelector(s);
function el(tag, props, ...filhos) {
  const e = Object.assign(document.createElement(tag), props);
  e.append(...filhos.flat().filter(f => f != null && f !== false));
  return e;
}
const botao = (texto, onclick, classe = 'btn') =>
  el('button', { type: 'button', className: classe, onclick: () => tentar(onclick) }, texto);
let eu = null, aba = 'inicio';

function aviso(texto, erro) {
  const t = $('#toast');
  t.textContent = texto;
  t.className = 'on' + (erro ? ' err' : '');
  clearTimeout(aviso.h);
  aviso.h = setTimeout(() => { t.className = ''; }, 4000);
}
async function tentar(fn) {
  try { await fn(); } catch (e) { aviso(e.message, true); }
}
async function api(caminho, method = 'GET', corpo) {
  const r = await fetch('/api/' + caminho, {
    method,
    headers: corpo ? { 'Content-Type': 'application/json' } : {},
    body: corpo ? JSON.stringify(corpo) : undefined
  });
  const dados = r.status === 204 ? null : await r.json().catch(() => null);
  if (!r.ok) {
    if (r.status === 401 && eu) { eu = null; telaDeLogin(); }
    throw new Error(dados?.mensagem || 'Não foi possível concluir.');
  }
  return dados;
}

// campos: [chave, rótulo, tipo ou lista de opções [valor, texto], valor inicial]
function formulario(titulo, campos, enviar) {
  const d = $('#dlg');
  const entradas = campos.map(([k, rotulo, tipo = 'text', valor]) => {
    let c;
    if (Array.isArray(tipo)) c = el('select', {}, tipo.map(([v, t]) => el('option', { value: v }, t)));
    else if (tipo === 'area') c = el('textarea', { rows: 5 });
    else c = el('input', { type: tipo });
    c.name = k;
    if (valor != null) c.value = valor;
    return el('label', {}, rotulo, c);
  });
  const f = el('form', {}, el('h2', {}, titulo), entradas,
    el('button', { className: 'btn' }, 'Salvar'), botao('Cancelar', () => d.close(), 'ghost'));
  f.onsubmit = ev => {
    ev.preventDefault();
    tentar(async () => {
      const acessos = await enviar(Object.fromEntries(new FormData(f)));
      d.close();
      await tela();
      if (acessos?.length) mostrarCodigos(acessos);
      else aviso('Salvo.');
    });
  };
  d.replaceChildren(f);
  d.showModal();
}
function mostrarCodigos(acessos) {
  const d = $('#dlg');
  d.replaceChildren(el('h2', {}, 'Primeiro acesso'),
    el('p', {}, 'Anote agora: o código vale 7 dias e não aparece de novo.'),
    ...acessos.map(a => el('p', {}, `${a.nome ?? ''} | usuário: ${a.login} | código: ${a.codigo}`)),
    botao('Já anotei', () => d.close()));
  d.showModal();
}
// Remover fica em vermelho; com mais de 3 ações, as demais vão para "Mais".
const link = ([texto, fn]) => botao(texto, fn, texto === 'Remover' ? 'lk d' : 'lk');
function acoesDaLinha(acoes, item) {
  if (acoes.length <= 3) return acoes.map(link);
  const principais = acoes.filter(([t]) => t === 'Editar' || t === 'Remover');
  const outras = acoes.filter(a => !principais.includes(a));
  const mais = botao('Mais', () => {
    const d = $('#dlg');
    d.replaceChildren(el('h2', {}, item.nome ?? item.titulo),
      el('div', { className: 'opcoes' }, outras.map(([t, fn]) =>
        botao(t, async () => { d.close(); await fn(); }, 'ghost')),
        botao('Fechar', () => d.close())));
    d.showModal();
  }, 'lk');
  return [...principais.map(link), mais];
}
// Janela de confirmação no estilo do site: devolve true só se a pessoa confirmar.
function confirmar(titulo, texto, acao, classe = 'btn') {
  const d = $('#dlg');
  return new Promise(resolve => {
    const responder = sim => { d.close(); resolve(sim); };
    d.replaceChildren(el('h2', {}, titulo), el('p', {}, texto),
      el('div', { className: 'row' }, botao('Cancelar', () => responder(false), 'ghost'),
        botao(acao, () => responder(true), classe)));
    d.oncancel = () => resolve(false); // tecla Esc
    d.showModal();
  });
}
async function excluir(caminho, nome) {
  if (!await confirmar('Remover', `Remover ${nome}?`, 'Remover', 'btn perigo')) return;
  await api(caminho, 'DELETE');
  await tela();
}

function telaDeLogin() {
  const usuario = el('input', { autocomplete: 'username', required: true });
  const senha = el('input', { type: 'password', autocomplete: 'current-password', required: true });
  const f = el('form', { className: 'lf' }, el('h2', {}, 'Entrar'),
    el('label', {}, 'Usuário', usuario), el('label', {}, 'Senha ou código de acesso', senha),
    el('button', { className: 'btn' }, 'Entrar'));
  f.onsubmit = ev => {
    ev.preventDefault();
    tentar(async () => {
      eu = (await api('sessao', 'POST', { login: usuario.value, senha: senha.value })).usuario;
      aba = 'inicio';
      await tela();
    });
  };
  $('#app').replaceChildren(el('div', { className: 'login' }, el('div', { className: 'hero' },
    el('img', { src: 'logo.png', alt: '', width: 120 }), el('h1', {}, 'Seja bem-vindo!'),
    el('p', {}, 'Evangelizare: a catequese da nossa comunidade, com notícias e atividades em um só lugar.')), f));
}
function telaDeSenha() {
  const atual = el('input', { type: 'password', required: true });
  const nova = el('input', { type: 'password', required: true });
  const f = el('form', { className: 'lf' }, el('h2', {}, 'Crie a sua senha'),
    el('label', {}, 'Código ou senha atual', atual), el('label', {}, 'Nova senha', nova),
    el('button', { className: 'btn' }, 'Salvar'));
  f.onsubmit = ev => {
    ev.preventDefault();
    tentar(async () => {
      await api('usuario/senha', 'PUT', { senhaAtual: atual.value, novaSenha: nova.value });
      eu = await api('sessao');
      await tela();
    });
  };
  $('#app').replaceChildren(f);
}

const turmas = async () => (await api('turmas')).map(t => [t.id, t.nome]);
const TIPOS_DE_TURMA = [['CATEQUESE', 'Catequese Infantil'], ['CRISMA_JOVEM', 'Crisma Jovem'], ['CRISMA_ADULTO', 'Crisma Adulto']];
// aviso de lista vazia
const vazio = texto => el('p', { className: 'empty' }, texto);
const catequista = () => eu.perfil === 'CATEQUISTA' || eu.perfil === 'COORDENADOR';

// Cada aba: título, endereço, colunas, novo (opcional) e ações de cada linha.
// Ações de acesso (só administrador e coordenador).
const acesso = p => !eu.administrador ? [] : [
  ['Nova senha', async () => {
    if (!await confirmar('Nova senha', `Gerar um novo código para ${p.nome}? A senha atual deixa de valer.`, 'Gerar código')) return;
    mostrarCodigos([await api(`usuarios/${p.id}/senha`, 'POST')]);
  }],
  ['Desbloquear', async () => {
    await api(`usuarios/${p.id}/desbloqueio`, 'POST');
    aviso('Acesso desbloqueado.');
  }]
];

const ABAS = {
  noticias: {
    titulo: 'Notícias', url: 'noticias',
    colunas: [['Título', n => n.titulo], ['Texto', n => n.conteudo], ['Turma', n => n.turma ?? 'Geral']],
    novo: () => (eu.administrador || catequista()) && (async () => {
      const opcoes = [...(eu.administrador ? [['', 'Geral']] : []), ...await turmas()];
      formulario('Nova notícia', [['titulo', 'Título'], ['conteudo', 'Texto', 'area'],
        ['tipo', 'Tipo', [['AVISO', 'Aviso'], ['EVENTO', 'Evento'], ['FORMACAO', 'Formação'], ['CELEBRACAO', 'Celebração']]],
        ['turmaId', 'Turma', opcoes]],
        async v => { await api('noticias', 'POST', { ...v, turmaId: v.turmaId || null }); });
    }),
    acoes: n => eu.administrador ? [['Remover', () => excluir('noticias/' + n.id, n.titulo)]] : []
  },
  atividades: {
    titulo: 'Atividades', url: 'atividades',
    colunas: [['Título', a => a.titulo], ['Descrição', a => a.descricao], ['Prazo', a => a.prazo ?? 'Sem prazo'], ['Turma', a => a.turma]],
    novo: () => catequista() && (async () => formulario('Nova atividade',
      [['titulo', 'Título'], ['descricao', 'Descrição', 'area'], ['prazo', 'Prazo (opcional)', 'date'], ['turmaId', 'Turma', await turmas()]],
      async v => { await api('atividades', 'POST', { ...v, prazo: v.prazo || null }); })),
    acoes: a => [
      catequista() && ['Editar', () => formulario('Editar atividade',
        [['titulo', 'Título', 'text', a.titulo], ['descricao', 'Descrição', 'area', a.descricao], ['prazo', 'Prazo', 'date', a.prazo]],
        async v => { await api('atividades/' + a.id, 'PUT', { ...v, prazo: v.prazo || null }); })],
      (eu.administrador || catequista()) && ['Remover', () => excluir('atividades/' + a.id, a.titulo)]
    ]
  },
  turmas: {
    titulo: 'Turmas', url: 'turmas',
    colunas: [['Nome', t => t.nome], ['Tipo', t => Object.fromEntries(TIPOS_DE_TURMA)[t.tipo]], ['Catequistas', t => t.catequistas.map(c => c.nome).join(', ')]],
    novo: () => eu.administrador && (() => formularioDeTurma()),
    acoes: t => eu.administrador ? [['Editar', () => formularioDeTurma(t)], ['Remover', () => excluir('turmas/' + t.id, t.nome)]] : []
  },
  catequisandos: {
    titulo: 'Catequisandos', url: 'catequisandos?nome=',
    colunas: [['Nome', c => c.nome], ['Idade', c => c.idade], ['Telefone', c => c.telefone], ['Turma', c => c.turmaNome ?? 'Aguardando turma'],
      ['Responsáveis', c => c.responsaveis.map(r => `${r.nome} (${r.parentesco})`).join(', ')]],
    novo: () => (eu.administrador || catequista()) && (() => formularioDeCatequisando()),
    acoes: c => (eu.administrador || catequista()) ? [
      ['Editar', () => formularioDeCatequisando(c)],
      eu.administrador && ['Turma', async () => formulario('Definir turma', [['turmaId', 'Turma', await turmas(), c.turmaId]],
        v => api(`catequisandos/${c.id}/turma`, 'PUT', v))],
      ['Remover', () => excluir('catequisandos/' + c.id, c.nome + ' (e o responsável que não tiver outro catequisando)')],
      ...acesso(c)
    ] : []
  },
  catequistas: {
    titulo: 'Catequistas', url: 'catequistas',
    colunas: [['Nome', c => c.nome], ['Telefone', c => c.telefone], ['Ingresso', c => c.anoDeIngresso], ['Coordenador', c => c.coordenador ? 'Sim' : 'Não']],
    novo: () => () => formularioDeCatequista(),
    acoes: c => [
      ['Editar', () => formularioDeCatequista(c)],
      ['Turma', async () => formulario('Transferir', [['turmaId', 'Nova turma', await turmas()]],
        async v => { await api(`catequistas/${c.id}/turma`, 'PUT', v); })],
      [c.coordenador ? 'Tirar coordenação' : 'Tornar coordenador', async () => {
        await api(`catequistas/${c.id}/coordenador`, 'PUT', { coordenador: !c.coordenador });
        await tela();
      }],
      ['Remover', () => excluir('catequistas/' + c.id, c.nome)],
      ...acesso(c)
    ]
  },
  responsaveis: {
    titulo: 'Responsáveis', url: 'responsaveis',
    colunas: [['Nome', r => r.nome], ['Telefone', r => r.telefone]], acoes: r => acesso(r)
  },
  auditoria: {
    titulo: 'Registro de ações (500 mais recentes)', url: 'auditoria',
    colunas: [['Quando', r => r.quando.slice(0, 16).replace('T', ' ')], ['Quem', r => r.operador], ['Ação', r => r.acao], ['Alvo', r => r.alvo], ['Resultado', r => r.resultado]],
    acoes: () => []
  }
};

function formularioDeTurma(t) {
  return tentar(async () => {
    const lista = (await api('catequistas')).map(c => [c.id, c.nome]);
    formulario(t ? 'Editar turma' : 'Nova turma', [['nome', 'Nome', 'text', t?.nome],
      ['tipo', 'Tipo', TIPOS_DE_TURMA, t?.tipo],
      ['c1', 'Catequista', lista, t?.catequistas[0]?.id],
      ['c2', 'Segundo catequista', [['', 'Nenhum'], ...lista], t?.catequistas[1]?.id ?? '']],
      async v => {
        await api(t ? 'turmas/' + t.id : 'turmas', t ? 'PUT' : 'POST',
          { nome: v.nome, tipo: v.tipo, catequistas: [v.c1, v.c2].filter(Boolean) });
      });
  });
}
function formularioDeCatequista(c) {
  formulario(c ? 'Editar catequista' : 'Novo catequista', [
    ...(c ? [] : [['nome', 'Nome completo']]), ['telefone', 'Telefone', 'tel', c?.telefone],
    ['dataNascimento', 'Data de nascimento', 'date', c?.dataNascimento], ['anoDeIngresso', 'Ano de ingresso', 'text', c?.anoDeIngresso]],
    async v => {
      const r = await api(c ? 'catequistas/' + c.id : 'catequistas', c ? 'PUT' : 'POST', { ...v });
      return r ? [{ nome: r.catequista.nome, login: r.login, codigo: r.codigo }] : [];
    });
}
async function formularioDeCatequisando(c) {
  const conhecidos = (await api('responsaveis')).map(r => [r.id, r.nome]);
  const campos = [
    ...(c ? [] : [['nome', 'Nome completo']]), ['telefone', 'Telefone', 'tel', c?.telefone], ['dataNascimento', 'Data de nascimento', 'date', c?.dataNascimento],
    ...(c ? [] : [['turmaId', 'Turma', [...(eu.administrador ? [['', 'Aguardando turma']] : []), ...await turmas()]]]),
    ...(c?.responsaveis ?? []).map((r, n) => ['p' + n, `Parentesco de ${r.nome} (apague para desvincular)`, 'text', r.parentesco]),
    ['rid', 'Acrescentar responsável já cadastrado', [['', 'Não'], ...conhecidos]],
    ['rnome', 'Ou novo responsável: nome'], ['rtel', 'Telefone do novo responsável', 'tel'],
    ['rnasc', 'Nascimento do novo responsável', 'date'], ['parentesco', 'Parentesco']];
  formulario(c ? 'Editar ' + c.nome : 'Novo catequisando', campos, async v => {
    // na edição a lista substitui a atual, então os vínculos existentes vão junto
    const responsaveis = (c?.responsaveis ?? []).map((r, n) => ({ id: r.id, parentesco: v['p' + n].trim() }))
      .filter(r => r.parentesco);
    if (v.rid) responsaveis.push({ id: v.rid, parentesco: v.parentesco });
    else if (v.rnome) responsaveis.push({ nome: v.rnome, telefone: v.rtel, dataNascimento: v.rnasc || null, parentesco: v.parentesco });
    const corpo = { nome: v.nome, telefone: v.telefone, dataNascimento: v.dataNascimento || null, turmaId: v.turmaId || null, responsaveis };
    if (c) return api('catequisandos/' + c.id, 'PUT', corpo);
    return (await api('catequisandos', 'POST', corpo)).acessos;
  });
}

// o nome da coluna fica na célula para o CSS mostrar no celular
function celula(rotulo, ...conteudo) {
  const td = el('td', {}, ...conteudo);
  td.setAttribute('data-rotulo', rotulo);
  return td;
}

// Barra superior: o dia a dia fica à vista; cadastros e conta ficam em menus.
function montarMenu(permitidas) {
  const nome = k => ABAS[k]?.titulo.split(' (')[0] ?? { frequencia: 'Frequência', perfil: 'Meu perfil' }[k] ?? 'Início';
  const item = k => botao(nome(k), async () => { aba = k; await tela(); }, k === aba ? 'on' : '');
  const grupo = (rotulo, ativo, itens, classe = '') => el('details', { className: 'grupo ' + classe },
    el('summary', { className: ativo ? 'on' : '' }, rotulo), el('div', {}, itens));
  const principais = ['noticias', 'atividades'];
  const cadastros = permitidas.filter(k => !principais.includes(k) && k !== 'frequencia');
  const sair = botao('Sair', async () => { await api('sessao', 'DELETE'); eu = null; telaDeLogin(); }, '');
  return el('nav', { className: 'side' }, el('div', { className: 'brand' }, 'Evangelizare'),
    ['inicio', ...principais.filter(k => permitidas.includes(k)), 'frequencia'].map(item),
    cadastros.length > 1 ? grupo('Cadastros', cadastros.includes(aba), cadastros.map(item)) : cadastros.map(item),
    el('div', { className: 'sp' }),
    grupo(eu.nome.split(' ')[0], aba === 'perfil', [item('perfil'), sair], 'conta'));
}

// fecha o menu aberto ao clicar fora dele ou apertar Esc
const fecharMenus = alvo => document.querySelectorAll('.grupo[open]')
  .forEach(g => { if (!g.contains(alvo)) g.open = false; });
document.addEventListener('click', e => fecharMenus(e.target));
document.addEventListener('keydown', e => { if (e.key === 'Escape') fecharMenus(null); });

async function tela() {
  if (eu.trocaDeSenhaObrigatoria) return telaDeSenha();
  const permitidas = eu.administrador ? Object.keys(ABAS)
    : { CATEQUISTA: ['noticias', 'atividades', 'turmas', 'catequisandos', 'responsaveis'],
        CATEQUISANDO: ['noticias', 'atividades', 'turmas'],
        RESPONSAVEL: ['noticias', 'atividades', 'turmas', 'catequisandos'] }[eu.perfil] ?? ['noticias'];
  const a = ABAS[aba];
  const itens = a ? await api(a.url) : [];
  const novo = a?.novo?.();
  const menu = montarMenu(permitidas);
  let conteudo;
  if (!a) conteudo = aba === 'perfil' ? await perfil() : aba === 'frequencia' ? await frequencia() : await inicio();
  else {
    let lista;
    if (!itens.length) lista = vazio('Nada por aqui ainda.');
    else if (aba === 'noticias' || aba === 'atividades') {
      lista = el('div', { className: 'cartoes' }, itens.map(i => cartao(aba, i,
        a.acoes(i).filter(Boolean).map(link))));
    } else {
      lista = el('div', { className: 'wrap' }, el('table', {},
        el('tr', {}, a.colunas.map(([t]) => el('th', {}, t)), el('th', {}, '')),
        itens.map(i => el('tr', {}, a.colunas.map(([t, f]) => celula(t, String(f(i) ?? ''))),
          celula('', acoesDaLinha(a.acoes(i).filter(Boolean), i))))));
    }
    conteudo = [el('div', { className: 'top' }, el('h1', {}, a.titulo), novo && botao('Adicionar', novo)), lista];
  }
  $('#app').replaceChildren(el('div', { className: 'app' }, menu, el('main', { className: 'main' }, conteudo)));
}

const data = d => d ? d.slice(0, 10).split('-').reverse().join('/') : '';
function cartao(tipo, i, acoes = []) {
  const noticia = tipo === 'noticias';
  return el('article', { className: 'card' },
    el('small', {}, noticia ? `${i.turma ?? 'Toda a comunidade'} · ${data(i.dataPublicacao)}`
      : `${i.turma} · ${i.prazo ? 'entregar até ' + data(i.prazo) : 'sem prazo'}`),
    el('h3', {}, i.titulo), el('p', {}, noticia ? i.conteudo : i.descricao), el('div', {}, acoes));
}

async function perfil() {
  const p = await api('perfil');
  const linha = (rotulo, valor) => el('p', {}, el('b', {}, rotulo + ': '), String(valor || 'Não informado'));
  const pessoa = x => [linha('Telefone', x.telefone), linha('Idade', x.idade + ' anos'),
    linha('Nascimento', data(x.dataNascimento))];
  const turma = t => !t ? [linha('Turma', 'Aguardando turma')]
    : [linha('Turma', t.nome), linha('Catequistas', t.catequistas.join(', '))];

  const arquivo = el('input', { type: 'file', accept: 'image/*', hidden: true });
  arquivo.onchange = () => tentar(async () => {
    if (!arquivo.files[0]) return;
    await api('perfil/foto', 'PUT', { foto: await reduzir(arquivo.files[0]) });
    await tela();
  });
  return [
    el('div', { className: 'top' }, el('h1', {}, 'Perfil')),
    el('div', { className: 'cartoes' },
      el('article', { className: 'card' },
        p.temFoto ? el('img', { className: 'foto', src: 'api/perfil/foto?' + Date.now(), alt: 'Sua foto' })
          : el('div', { className: 'foto' }, p.nome[0]),
        el('h3', {}, p.nome), linha('Tipo de usuário', p.perfil), linha('Usuário', p.login), pessoa(p),
        p.turmas.flatMap(turma), p.perfil === 'Catequisando' && !p.turmas.length && turma(null),
        arquivo, botao(p.temFoto ? 'Trocar foto' : 'Colocar foto', () => arquivo.click()),
        p.temFoto && botao('Remover foto', async () => { await api('perfil/foto', 'DELETE'); await tela(); }, 'lk d')),
      p.filhos.map(f => el('article', { className: 'card' },
        el('h3', {}, f.nome), linha('Parentesco', f.parentesco), pessoa(f), turma(f.turma))))
  ];
}

// Recorta ao centro, reduz para 256 px e converte em JPEG (sem os dados de local da câmera).
async function reduzir(file) {
  const img = await createImageBitmap(file, { imageOrientation: 'from-image' });
  const lado = Math.min(img.width, img.height);
  const tela = el('canvas', { width: 256, height: 256 });
  tela.getContext('2d').drawImage(img, (img.width - lado) / 2, (img.height - lado) / 2,
    lado, lado, 0, 0, 256, 256);
  return tela.toDataURL('image/jpeg', 0.85).split(',')[1];
}

const SITUACOES = [['PRESENTE', 'Presente'], ['FALTA', 'Falta'], ['JUSTIFICADA', 'Falta justificada']];
let chamada = { turma: '', data: '' };

async function frequencia() {
  const titulo = el('div', { className: 'top' }, el('h1', {}, 'Frequência'));
  if (eu.perfil === 'RESPONSAVEL' || eu.perfil === 'CATEQUISANDO') {
    const alunos = await api('frequencia/minha');
    return [titulo, el('div', { className: 'cartoes' }, alunos.map(a => el('article', { className: 'card' },
      el('h3', {}, a.nome), el('p', {}, `Faltas: ${a.faltas} · Justificadas: ${a.justificadas}`),
      a.registros.length ? a.registros.map(r => el('p', {}, `${data(r.data)}: ${Object.fromEntries(SITUACOES)[r.situacao]}`
        + (r.motivo ? ` (${r.motivo})` : ''))) : el('p', {}, 'Nenhum encontro registrado.'))))];
  }
  // catequista vê as próprias turmas; a administração vê todas
  const turmasVisiveis = (await api('turmas')).filter(t => eu.administrador || t.catequistas.some(c => c.id === eu.id));
  if (!turmasVisiveis.length) return [titulo, vazio('Você ainda não tem turma.')];
  const d = new Date();
  const hoje = new Date(d - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  if (!turmasVisiveis.some(t => t.id === chamada.turma)) chamada.turma = turmasVisiveis[0].id;
  chamada.data ||= hoje;

  const turma = el('select', {}, turmasVisiveis.map(t => el('option', { value: t.id }, t.nome)));
  turma.value = chamada.turma;
  const dia = el('input', { type: 'date', value: chamada.data, max: hoje });
  turma.onchange = dia.onchange = () => tentar(async () => {
    chamada = { turma: turma.value, data: dia.value };
    await tela();
  });
  const { podeMarcar, alunos } = await api(`frequencia/turmas/${chamada.turma}?data=${chamada.data}`);
  const linhas = alunos.map(a => {
    const situacao = el('select', { disabled: !podeMarcar },
      [['', 'Não marcado'], ...SITUACOES].map(([v, t]) => el('option', { value: v }, t)));
    situacao.value = a.situacao ?? '';
    const motivo = el('input', { value: a.motivo ?? '', maxLength: 200, disabled: !podeMarcar, placeholder: 'Motivo, se justificada' });
    return { a, situacao, motivo };
  });
  const salvar = botao('Salvar chamada', async () => {
    const marcas = linhas.filter(l => l.situacao.value)
      .map(l => ({ id: l.a.id, situacao: l.situacao.value, motivo: l.motivo.value }));
    await api('frequencia/turmas/' + chamada.turma, 'PUT', { data: chamada.data, marcas });
    await tela();
    aviso('Chamada salva.');
  });
  return [titulo,
    el('div', { className: 'filtros' }, el('label', {}, 'Turma', turma), el('label', {}, 'Data', dia)),
    !linhas.length ? vazio('Nenhum aluno nesta turma.') : el('div', { className: 'wrap' }, el('table', {},
      el('tr', {}, ['Aluno', 'Situação', 'Motivo', 'Faltas', 'Justificadas'].map(t => el('th', {}, t))),
      linhas.map(l => el('tr', {}, celula('Aluno', l.a.nome), celula('Situação', l.situacao), celula('Motivo', l.motivo),
        celula('Faltas', String(l.a.faltas)), celula('Justificadas', String(l.a.justificadas)))))),
    podeMarcar && linhas.length > 0 && salvar];
}

async function inicio() {
  async function secao(tipo, titulo, vazio) {
    const itens = await api(tipo);
    return el('section', {},
      el('div', { className: 'top' }, el('h2', {}, titulo),
        itens.length > 3 && botao('Ver todas', async () => { aba = tipo; await tela(); }, 'lk')),
      itens.length ? itens.slice(0, 3).map(i => cartao(tipo, i)) : el('p', { className: 'empty' }, vazio));
  }
  const frase = { RESPONSAVEL: 'Acompanhe de perto a caminhada de quem você ama.',
    CATEQUISANDO: 'Que bom ter você aqui. Veja o que há de novo na sua caminhada.' }[eu.perfil]
    ?? 'Que bom ter você aqui. Obrigado por servir à nossa comunidade.';
  return [
    el('header', { className: 'boas-vindas' }, el('img', { src: 'logo.png', alt: '', width: 96 }),
      el('div', {}, el('h1', {}, `Paz e bem, ${eu.nome.split(' ')[0]}!`), el('p', {}, frase),
        el('div', { className: 'faixas' }, el('i'), el('i'), el('i'), el('i')))),
    eu.administrador && el('p', {}, botao('Cadastrar administrador', () => formulario('Novo administrador',
      [['nome', 'Nome completo'], ['telefone', 'Telefone', 'tel'], ['dataNascimento', 'Data de nascimento', 'date']],
      async v => [await api('administradores', 'POST', { ...v })]), 'ghost')),
    el('div', { className: 'colunas' },
      await secao('noticias', 'Notícias', 'Nenhuma notícia por enquanto.'),
      eu.perfil !== 'ADMINISTRADOR' && await secao('atividades', 'Atividades', 'Nenhuma atividade por enquanto.'))
  ];
}

tentar(async () => {
  try { eu = await api('sessao'); } catch { return telaDeLogin(); }
  await tela();
});