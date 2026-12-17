/* Life board mockup. Sample data only, nothing is stored. */
'use strict';

/* ---------- dates ---------- */
const day0 = new Date(); day0.setHours(0, 0, 0, 0);
const iso = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
const inDays = n => { const d = new Date(day0); d.setDate(d.getDate() + n); return iso(d); };
const parse = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d); };
const daysTo = s => Math.round((parse(s) - day0) / 864e5);
const fmt = (d, o) => d.toLocaleDateString('en-GB', o);
const plural = (n, w) => `${n} ${w}${n === 1 ? '' : 's'}`;

function dueWord(s) {
  const n = daysTo(s);
  if (n < 0) return `${plural(-n, 'day')} late`;
  if (n === 0) return 'Today';
  if (n === 1) return 'Tomorrow';
  if (n < 7) return fmt(parse(s), { weekday: 'long' });
  return fmt(parse(s), { day: 'numeric', month: 'short' });
}
function dueSentence(s) {
  const n = daysTo(s), w = dueWord(s);
  if (n < 0) return w;
  return n < 2 ? `due ${w.toLowerCase()}` : `due on ${w}`;
}
const leftWord = s => { const n = daysTo(s); return n < 0 ? 'Late' : n === 0 ? 'Today' : plural(n, 'day'); };

/* ---------- sample content ---------- */
const SUBJECTS = ['Statistics', 'History', 'Physics', 'English', 'Personal', 'Short film'];
const tone = s => { const i = SUBJECTS.indexOf(s); return i < 0 ? 4 : i; };

let db = {
  projects: [
    { id: 'film', name: 'Short film', what: 'Five minutes, shot around campus', tone: 0,
      steps: [['Script', 1], ['Storyboard', 1], ['Shoot', 0], ['Edit', 0], ['Share', 0]] },
    { id: 'board', name: 'Life board', what: 'This app', tone: 1,
      steps: [['Plan', 1], ['Choose a look', 0], ['Build home', 0], ['Sync', 0], ['Reminders', 0]] },
    { id: 'shiori', name: 'Shiori', what: 'Reading app for my phone', tone: 2,
      steps: [['Reader', 1], ['Highlights', 1], ['Folders', 1], ['Test', 0], ['Release', 0]] },
  ],
  items: [
    { id: 1, type: 'deadline', title: 'Return library books', subject: 'Personal', due: inDays(-1), remind: 'day' },
    { id: 2, type: 'deadline', title: 'Statistics problem set', subject: 'Statistics', due: inDays(1), remind: 'day' },
    { id: 3, type: 'deadline', title: 'History essay outline', subject: 'History', due: inDays(3), remind: 'day' },
    { id: 4, type: 'deadline', title: 'Physics lab report', subject: 'Physics', due: inDays(5), remind: 'three' },
    { id: 5, type: 'deadline', title: 'Book the camera', subject: 'Short film', due: inDays(6), remind: 'day', project: 'film', x: 700, y: 40 },
    { id: 6, type: 'deadline', title: 'English presentation', subject: 'English', due: inDays(9), remind: 'three' },
    { id: 7, type: 'deadline', title: 'Scholarship form', subject: 'Personal', due: inDays(13), remind: 'three' },
    { id: 8, type: 'deadline', title: 'Statistics final exam', subject: 'Statistics', due: inDays(20), remind: 'three' },

    { id: 20, type: 'thought', title: 'Explaining a topic out loud shows me exactly what I don’t know yet.', when: 'This morning' },
    { id: 21, type: 'thought', title: 'What if the film starts with the last scene?', when: 'Yesterday', project: 'film', x: 40, y: 36 },
    { id: 22, type: 'thought', title: 'Do the hardest subject first, before I open my phone.', when: 'Yesterday' },
    { id: 23, type: 'thought', title: 'Gift idea: a printed photo book of this year.', when: '3 days ago' },

    { id: 30, type: 'note', title: 'Statistics formulas', body: 'Standard error = s / √n. 95% interval = mean ± 1.96 × standard error.', when: 'Monday' },
    { id: 31, type: 'link', title: 'Confidence intervals, explained', url: 'khanacademy.org', when: 'Monday' },
    { id: 32, type: 'note', title: 'Essay sources so far', body: 'Two books from the library, one interview. Still need a newspaper from the time.', when: 'Last week' },

    { id: 40, type: 'note', title: 'Shots for Saturday', body: 'Staircase, empty canteen, rain on the window. Go early, before 8.', project: 'film', x: 330, y: 70, when: 'Yesterday' },
    { id: 41, type: 'link', title: 'How to storyboard with stick figures', url: 'youtube.com', project: 'film', x: 80, y: 260, when: 'Last week' },
    { id: 42, type: 'note', title: 'Characters', body: 'Mira, who is always late. The guard, who never speaks.', project: 'film', x: 430, y: 290, when: 'Last week' },

    { id: 50, type: 'thought', title: 'Everything is one kind of card. A thought can become a deadline later.', project: 'board', x: 60, y: 40, when: 'Today' },
    { id: 51, type: 'note', title: 'Must have', body: 'Works offline. Same board on phone and laptop. Reminders even without internet.', project: 'board', x: 360, y: 60, when: 'Today' },
    { id: 52, type: 'link', title: 'How installable web apps work', url: 'web.dev', project: 'board', x: 170, y: 280, when: 'Today' },

    { id: 60, type: 'note', title: 'Check on a second phone', body: 'Big PDFs, dragging files to folders, dark mode.', project: 'shiori', x: 60, y: 50, when: 'Today' },
    { id: 61, type: 'thought', title: 'Could my highlights from Shiori show up here?', project: 'shiori', x: 370, y: 40, when: 'Today' },
    { id: 62, type: 'link', title: 'Shiori code', url: 'github.com', project: 'shiori', x: 240, y: 270, when: 'Last week' },
  ],
};
let nextId = 100;

/* ---------- state ---------- */
const hash = new URLSearchParams(location.hash.slice(1));
const S = {
  look: ['shelf', 'notice', 'station'].includes(hash.get('look')) ? hash.get('look') : 'shelf',
  view: hash.get('view') === 'phone' ? 'phone' : 'laptop',
  project: db.projects.some(p => p.id === hash.get('project')) ? hash.get('project') : null,
  online: true, syncing: false, waiting: 0,
  boardMode: null,
  draft: { text: '', type: 'thought', due: inDays(1), auto: true },
};
const $ = (s, r = document) => r.querySelector(s);
const device = $('#device'), screenEl = $('#screen'), over = $('#over'), toastEl = $('#toast'), notifEl = $('#notif');
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const isSmall = () => device.clientWidth <= 640;

/* ---------- icons ---------- */
const I = (p, s = 20) => `<svg class="i" width="${s}" height="${s}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${p}</svg>`;
const ic = {
  search: I('<circle cx="11" cy="11" r="6.5"/><path d="m16 16 4.5 4.5"/>'),
  cloud: I('<path d="M7 18.5h10a4 4 0 0 0 .6-7.95A6 6 0 0 0 6.1 11.2 3.7 3.7 0 0 0 7 18.5Z"/><path d="m9.5 14 1.8 1.8 3.4-3.6"/>'),
  off: I('<path d="M7 18.5h10a4 4 0 0 0 .6-7.95A6 6 0 0 0 6.1 11.2 3.7 3.7 0 0 0 7 18.5Z"/><path d="m4 4 16 17"/>'),
  link: I('<path d="M10 14a4 4 0 0 0 5.7 0l3-3A4 4 0 0 0 13 5.300l-1 1"/><path d="M14 10a4 4 0 0 0-5.700 0l-3 3A4 4 0 0 0 11 18.700l1-1"/>', 17),
  note: I('<path d="M6 3.500h8l4.500 4.500v12.500h-12.500z"/><path d="M9 12h6M9 15.500h6"/>', 17),
  thought: I('<path d="M9 17.500c0-2-3-3.200-3-7a6 6 0 0 1 12 0c0 3.800-3 5-3 7z"/><path d="M10 20.800h4"/>', 17),
  deadline: I('<rect x="4" y="5.500" width="16" height="15" rx="1.500"/><path d="M4 10h16M8.500 3v4M15.500 3v4"/>', 17),
  plus: I('<path d="M12 5v14M5 12h14"/>'),
  back: I('<path d="M14.500 5.500 8 12l6.500 6.500"/>'),
  check: I('<path d="m5 12.500 4.500 4.500L19 7.500"/>', 16),
  close: I('<path d="m6 6 12 12M18 6 6 18"/>'),
  bell: I('<path d="M6 16.500V11a6 6 0 0 1 12 0v5.500l1.500 1.500h-15z"/><path d="M10 20.800h4"/>'),
};
const TYPES = { thought: 'Thought', deadline: 'Deadline', link: 'Link', note: 'Note' };

/* ---------- queries ---------- */
const open = t => db.items.filter(i => i.type === t && !i.done);
const deadlines = () => open('deadline').sort((a, b) => a.due.localeCompare(b.due));
const nextUp = () => deadlines().find(d => daysTo(d.due) >= 0);
const thoughts = () => open('thought').filter(t => !t.project).sort((a, b) => (b.fresh || 0) - (a.fresh || 0));
const material = () => db.items.filter(i => (i.type === 'note' || i.type === 'link') && !i.project).sort((a, b) => (b.fresh || 0) - (a.fresh || 0));
const project = id => db.projects.find(p => p.id === id);
const item = id => db.items.find(i => i.id === Number(id));
const nextStep = p => p.steps.find(s => !s[1]);
const doneCount = p => p.steps.filter(s => s[1]).length;

/* ---------- shared pieces ---------- */
function syncHtml() {
  const t = S.syncing ? 'Syncing…' : S.online ? 'Synced' : S.waiting ? `Offline, ${plural(S.waiting, 'change')} waiting` : 'Offline, saved here';
  return `<span class="sync${S.online ? '' : ' is-off'}" role="status">${S.online ? ic.cloud : ic.off}<span>${t}</span></span>`;
}
const tools = () => `<div class="tools">${syncHtml()}<button class="iconbtn" data-act="search" aria-label="Search everything">${ic.search}</button></div>`;
const checkBtn = d => `<button class="check" data-act="done" data-id="${d.id}" aria-label="Mark ${esc(d.title)} as done">${ic.check}</button>`;

function captureForm(where) {
  const d = S.draft;
  return `<form class="capture" data-form="capture">
    <label for="cap-${where}">What’s on your mind?</label>
    <textarea id="cap-${where}" name="text" rows="${where === 'sheet' ? 3 : 2}" placeholder="A thought, a deadline, a link">${esc(d.text)}</textarea>
    <div class="cap-row">
      <div class="kinds" role="group" aria-label="Save it as">
        ${Object.entries(TYPES).map(([k, v]) => `<button type="button" data-act="kind" data-kind="${k}" aria-pressed="${d.type === k}">${v}</button>`).join('')}
      </div>
      <input type="date" name="due" aria-label="Due date" value="${d.due}" ${d.type === 'deadline' ? '' : 'hidden'}>
      <button class="primary" type="submit">Save</button>
    </div>
  </form>`;
}
const capBar = () => `<div class="capbar"><button data-act="capture"><span>What’s on your mind?</span>${ic.plus}</button></div>`;

const materialRow = m => `<li><button class="row" data-act="open" data-id="${m.id}">${ic[m.type]}<span class="row-t">${esc(m.title)}</span><span class="row-m">${esc(m.type === 'link' ? m.url : m.when)}</span></button></li>`;
const emptyThoughts = '<p class="empty">No loose thoughts. Write the next one down before it’s gone.</p>';
const emptyDeadlines = '<p class="empty">Nothing is due. Add a deadline when you get one.</p>';

/* ---------- look 1: Shelf ---------- */
function homeShelf() {
  const list = deadlines(), n = nextUp();
  const books = list.map(d => {
    const far = daysTo(d.due) >= 7, late = daysTo(d.due) < 0;
    return `<li class="slot${far ? ' far' : ''}${late ? ' late' : ''}">
      <button class="book t${tone(d.subject)}" data-act="open" data-id="${d.id}" ${far ? `title="${esc(d.title)}"` : ''}>
        ${n && d.id === n.id ? '<span class="ribbon" aria-hidden="true"></span>' : ''}
        <span class="book-t">${esc(d.title)}</span>${far ? '' : `<span class="book-s">${esc(d.subject)}</span>`}
      </button>
      <div class="under">${far ? '' : checkBtn(d)}<span>${dueWord(d.due)}</span></div>
    </li>`;
  }).join('');
  return `<div class="home shelf">
    <header class="top">
      <div><h1>${n ? `${esc(n.title)}, ${dueSentence(n.due)}.` : 'Nothing due. Enjoy the quiet.'}</h1>
      <p class="date">${fmt(day0, { weekday: 'long', day: 'numeric', month: 'long' })}</p></div>
      ${tools()}
    </header>
    <section aria-label="Deadlines" class="shelf-wrap"><ul class="books">${books}
      <li class="slot add"><button class="book ghost" data-act="capture" data-kind="deadline">${ic.plus}<span>Add a deadline</span></button><div class="under"></div></li>
      <li class="slot rest" aria-hidden="true"><div class="under"></div></li></ul></section>
    <div class="cols">
      <div class="col-main">
        ${captureForm('inline')}
        <section><h2>Thoughts</h2>
          ${thoughts().length ? `<ul class="thoughts">${thoughts().map(t => `<li><button data-act="open" data-id="${t.id}"><span class="th-t">${esc(t.title)}</span><span class="th-w">${esc(t.when)}</span></button></li>`).join('')}</ul>` : emptyThoughts}
        </section>
      </div>
      <div class="col-side">
        <section><h2>Projects</h2><ul class="projects">${db.projects.map(p => `<li><button data-act="project" data-id="${p.id}">
          <span class="p-n">${esc(p.name)}</span><span class="p-x">${nextStep(p) ? `Next: ${esc(nextStep(p)[0])}` : 'Finished'}</span>
          <span class="p-bar" role="img" aria-label="${doneCount(p)} of ${p.steps.length} steps done"><i style="width:${doneCount(p) / p.steps.length * 100}%"></i></span>
        </button></li>`).join('')}</ul></section>
        <section><h2>Links and notes</h2><ul class="rows">${material().map(materialRow).join('')}</ul></section>
      </div>
    </div>
  </div>${capBar()}`;
}

/* ---------- look 2: Noticeboard ---------- */
const tilt = id => [-1.6, 1.1, -0.7, 1.8, -1.2, 0.6][id % 6];
function homeNotice() {
  const list = deadlines(), n = list.length;
  const papers = list.map((d, i) => {
    const t = (i + .5) / n, y = 2 * t * (1 - t) * 62;
    const late = daysTo(d.due) < 0, soon = !late && daysTo(d.due) <= 1;
    return `<li style="--y:${y.toFixed(1)}px;--r:${tilt(d.id) * .8}deg"><div class="paper t${tone(d.subject)}${late ? ' late' : ''}${soon ? ' soon' : ''}">
      <span class="peg" aria-hidden="true"></span>
      <button class="paper-b" data-act="open" data-id="${d.id}"><span class="pa-d">${dueWord(d.due)}</span><span class="pa-t">${esc(d.title)}</span><span class="pa-s">${esc(d.subject)}</span></button>
      ${checkBtn(d)}</div></li>`;
  }).join('');
  return `<div class="home notice">
    <div class="nb-top">
      <div class="cal" aria-label="Today"><span class="cal-m">${fmt(day0, { month: 'long' })}</span><span class="cal-n">${day0.getDate()}</span><span class="cal-d">${fmt(day0, { weekday: 'long' })}</span></div>
      <section class="string" aria-label="Deadlines">
        ${n ? `<div class="string-in"><svg class="cord" viewBox="0 0 100 66" preserveAspectRatio="none" aria-hidden="true"><path d="M0 2 Q50 64 100 2" fill="none" vector-effect="non-scaling-stroke"/></svg><ul>${papers}</ul></div>` : emptyDeadlines}
      </section>
      ${tools()}
    </div>
    <div class="nb-mid">
      ${captureForm('inline')}
      <section class="nb-projects"><h2>Projects</h2><ul>${db.projects.map((p, i) => `<li style="--r:${[-.8, .7, -.5][i]}deg"><button class="index" data-act="project" data-id="${p.id}">
        <span class="pin-dot" aria-hidden="true"></span><span class="p-n">${esc(p.name)}</span>
        <span class="ticks">${p.steps.map(s => `<span class="${s[1] ? 'on' : ''}">${s[1] ? ic.check : '<i></i>'}${esc(s[0])}</span>`).join('')}</span>
      </button></li>`).join('')}</ul></section>
    </div>
    <div class="nb-low">
      <section><h2>Thoughts</h2>${thoughts().length ? `<ul class="stickies">${thoughts().map(t => `<li style="--r:${tilt(t.id)}deg"><button class="sticky c${t.id % 4}" data-act="open" data-id="${t.id}"><span>${esc(t.title)}</span><small>${esc(t.when)}</small></button></li>`).join('')}</ul>` : emptyThoughts}</section>
      <section class="nb-list"><h2>Links and notes</h2><div class="sheetpaper"><ul class="rows">${material().map(materialRow).join('')}</ul></div></section>
    </div>
  </div>${capBar()}`;
}

/* ---------- look 3: Station ---------- */
const clock = () => new Date().toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' });
function homeStation() {
  const list = deadlines(), n = nextUp();
  return `<div class="home station">
    <header class="top"><div class="now"><span class="clock" id="clock">${clock()}</span><span class="date">${fmt(day0, { weekday: 'long', day: 'numeric', month: 'long' })}</span></div>${tools()}</header>
    <div class="st-grid">
      <section class="dep"><h2>Deadlines</h2>${list.length ? `<ul>${list.map(d => `<li class="${daysTo(d.due) < 0 ? 'late' : n && d.id === n.id ? 'next' : ''}">
        <button class="dep-b" data-act="open" data-id="${d.id}"><span class="d-w">${dueWord(d.due)}</span><span class="d-t">${esc(d.title)}</span><span class="d-s">${esc(d.subject)}</span><span class="d-l">${leftWord(d.due)}</span></button>${checkBtn(d)}</li>`).join('')}</ul>` : emptyDeadlines}</section>
      <section class="lines"><h2>Projects</h2><ul>${db.projects.map(p => { const c = p.steps.findIndex(s => !s[1]); return `<li><button class="line l${p.tone}" data-act="project" data-id="${p.id}">
        <span class="p-n">${esc(p.name)}</span><span class="p-x">${c < 0 ? 'Finished' : `Next: ${esc(p.steps[c][0])}`}</span>
        <span class="stops">${p.steps.map((s, i) => `<span class="${s[1] ? 'on' : i === c ? 'cur' : ''}"><i></i><b>${esc(s[0])}</b></span>`).join('')}</span></button></li>`; }).join('')}</ul></section>
      <div class="st-side">
        ${captureForm('inline')}
        <section><h2>Thoughts</h2>${thoughts().length ? `<ul class="thoughts">${thoughts().map(t => `<li><button data-act="open" data-id="${t.id}"><span class="th-t">${esc(t.title)}</span><span class="th-w">${esc(t.when)}</span></button></li>`).join('')}</ul>` : emptyThoughts}</section>
        <section><h2>Links and notes</h2><ul class="rows">${material().map(materialRow).join('')}</ul></section>
      </div>
    </div>
  </div>${capBar()}`;
}

/* ---------- project pinboard ---------- */
function pinHtml(c) {
  const meta = c.type === 'deadline' ? dueWord(c.due) : c.type === 'link' ? c.url : c.when;
  return `<li class="pin k-${c.type}" data-pin="${c.id}" tabindex="0" role="button" aria-label="${TYPES[c.type]}: ${esc(c.title || 'empty')}. Arrow keys move it, Enter opens it." style="left:${c.x ?? 60}px;top:${c.y ?? 60}px;--r:${tilt(c.id)}deg">
    <span class="pin-t">${esc(c.title) || 'Empty note'}</span>${c.body ? `<span class="pin-b">${esc(c.body)}</span>` : ''}
    <span class="pin-m">${ic[c.type]}${esc(meta)}</span></li>`;
}
function boardView() {
  const p = project(S.project), cards = db.items.filter(i => i.project === p.id && !i.done);
  const mode = S.boardMode || (isSmall() ? 'list' : 'board');
  return `<div class="pb">
    <header class="pb-top">
      <button class="iconbtn" data-act="home" aria-label="Back to home">${ic.back}</button>
      <div class="pb-name"><h1>${esc(p.name)}</h1><p>${esc(p.what)}</p></div>
      <div class="kinds" role="group" aria-label="Show cards as"><button data-act="mode" data-mode="board" aria-pressed="${mode === 'board'}">Board</button><button data-act="mode" data-mode="list" aria-pressed="${mode === 'list'}">List</button></div>
      <button class="primary" data-act="addcard">Add a card</button>
      ${syncHtml()}
    </header>
    <ul class="steps" aria-label="Steps">${p.steps.map((s, i) => `<li><button data-act="step" data-i="${i}" aria-pressed="${!!s[1]}"><span class="box">${s[1] ? ic.check : ''}</span>${esc(s[0])}</button></li>`).join('')}</ul>
    <div class="canvas-wrap"><ul class="canvas ${mode}">${cards.map(pinHtml).join('') || '<li class="empty">This board is empty. Add a card to start.</li>'}</ul></div>
  </div>`;
}

/* ---------- render ---------- */
let lastKey = '';
function render() {
  document.body.dataset.view = S.view;
  device.className = `device look-${S.look}`;
  const key = `${S.look}|${S.view}|${S.project}`, keep = key === lastKey;
  const y = screenEl.scrollTop, wrap = $('.canvas-wrap'), wx = wrap?.scrollLeft, wy = wrap?.scrollTop;
  const side = $('.books,.string', screenEl)?.scrollLeft;
  screenEl.innerHTML = S.project ? boardView() : { shelf: homeShelf, notice: homeNotice, station: homeStation }[S.look]();
  screenEl.scrollTop = keep ? y : 0;
  if (keep) {
    const w2 = $('.canvas-wrap'); if (w2) { w2.scrollLeft = wx; w2.scrollTop = wy; }
    const s2 = $('.books,.string', screenEl); if (s2 && side) s2.scrollLeft = side;
  }
  lastKey = key;
  document.querySelectorAll('.bar [data-look]').forEach(b => b.setAttribute('aria-pressed', b.dataset.look === S.look));
  document.querySelectorAll('.bar [data-view]').forEach(b => b.setAttribute('aria-pressed', b.dataset.view === S.view));
  document.querySelectorAll('.bar [data-net]').forEach(b => b.setAttribute('aria-pressed', (b.dataset.net === 'on') === S.online));
  const q = new URLSearchParams({ look: S.look, view: S.view }); if (S.project) q.set('project', S.project);
  history.replaceState(null, '', '#' + q);
}
function changed() { if (!S.online) S.waiting++; render(); }

/* ---------- toast and undo ---------- */
let toastTimer, undoDb;
function toast(msg, undo) {
  undoDb = undo || null;
  toastEl.innerHTML = `<div class="toast"><span>${esc(msg)}</span>${undo ? '<button data-act="undo">Undo</button>' : ''}</div>`;
  clearTimeout(toastTimer); toastTimer = setTimeout(() => { toastEl.innerHTML = ''; }, 5000);
}
const snap = () => JSON.stringify(db);

/* ---------- sheets ---------- */
let returnFocus, sheetKind = null;
function sheet(kind, label, inner) {
  if (!sheetKind) returnFocus = document.activeElement;
  sheetKind = kind;
  over.innerHTML = `<div class="scrim" data-act="close"></div><div class="sheet s-${kind}" role="dialog" aria-modal="true" aria-label="${label}">${inner}</div>`;
  screenEl.inert = true;
}
function closeSheet() {
  if (!sheetKind) return;
  sheetKind = null; over.innerHTML = ''; screenEl.inert = false;
  db.items = db.items.filter(i => i.title.trim() || i.body); // drop cards that were never filled in
  render();
  if (returnFocus?.isConnected) returnFocus.focus();
}
const opt = (v, t, cur) => `<option value="${v}"${v === cur ? ' selected' : ''}>${esc(t)}</option>`;
function cardSheet(id, focus) {
  const c = item(id); if (!c) return;
  const f = (name, label, input) => `<label class="f"><span>${label}</span>${input}</label>`;
  sheet('card', 'Card', `
    <div class="sh-head"><div class="kinds" role="group" aria-label="Type of card">${Object.entries(TYPES).map(([k, v]) => `<button data-act="retype" data-id="${c.id}" data-kind="${k}" aria-pressed="${c.type === k}">${v}</button>`).join('')}</div>
    <button class="iconbtn" data-act="close" aria-label="Close">${ic.close}</button></div>
    <div class="fields" data-card="${c.id}">
      ${f('title', c.type === 'thought' ? 'Thought' : 'Title', `<textarea name="title" rows="2">${esc(c.title)}</textarea>`)}
      ${c.type === 'note' ? f('body', 'Note', `<textarea name="body" rows="4">${esc(c.body)}</textarea>`) : ''}
      ${c.type === 'link' ? f('url', 'Link', `<input name="url" value="${esc(c.url)}">`) : ''}
      ${c.type === 'deadline' ? `<div class="two">${f('due', 'Due', `<input type="date" name="due" value="${c.due}">`)}
        ${f('remind', 'Phone reminder', `<select name="remind">${opt('day', 'The evening before', c.remind)}${opt('three', '3 days before', c.remind)}${opt('morning', 'That morning', c.remind)}${opt('none', 'No reminder', c.remind)}</select>`)}</div>` : ''}
      ${f('project', 'Project', `<select name="project">${opt('', 'None', c.project || '')}${db.projects.map(p => opt(p.id, p.name, c.project)).join('')}</select>`)}
    </div>
    <div class="sh-foot"><button class="quiet" data-act="delete" data-id="${c.id}">Delete</button>${c.type === 'deadline' ? `<button class="primary" data-act="done" data-id="${c.id}">Mark as done</button>` : ''}</div>`);
  const t = $('textarea', over); if (focus) t.focus(); else $('.sh-head .iconbtn', over).focus();
}
function captureSheet(kind) {
  if (kind) { S.draft.type = kind; S.draft.auto = false; }
  sheet('capture', 'Add something', captureForm('sheet'));
  $('textarea', over).focus();
}
function results(q) {
  const k = q.trim().toLowerCase();
  const hits = db.items.filter(i => !i.done && (!k || [i.title, i.body, i.url, i.subject].join(' ').toLowerCase().includes(k))).slice(0, 30);
  const ps = db.projects.filter(p => k && (p.name + ' ' + p.what).toLowerCase().includes(k));
  if (!hits.length && !ps.length) return `<p class="empty">Nothing matches “${esc(q)}”. Try a shorter word.</p>`;
  return `<ul class="rows">${ps.map(p => `<li><button class="row" data-act="project" data-id="${p.id}">${ic.note}<span class="row-t">${esc(p.name)}</span><span class="row-m">Project</span></button></li>`).join('')}${hits.map(i => `<li><button class="row" data-act="open" data-id="${i.id}">${ic[i.type]}<span class="row-t">${esc(i.title)}</span><span class="row-m">${i.type === 'deadline' ? dueWord(i.due) : i.project ? esc(project(i.project).name) : TYPES[i.type]}</span></button></li>`).join('')}</ul>`;
}
function searchSheet() {
  sheet('search', 'Search', `<div class="sh-head"><input type="search" id="q" placeholder="Search everything" aria-label="Search everything"><button class="iconbtn" data-act="close" aria-label="Close">${ic.close}</button></div><div id="hits">${results('')}</div>`);
  $('#q').focus();
}

/* ---------- actions ---------- */
const looksLikeLink = t => /^(https?:\/\/|www\.)\S+$/i.test(t.trim());
function setKind(k) {
  S.draft.type = k;
  document.querySelectorAll('.capture').forEach(f => {
    f.querySelectorAll('[data-kind]').forEach(b => b.setAttribute('aria-pressed', b.dataset.kind === k));
    f.elements.due.hidden = k !== 'deadline';
  });
}
function saveCapture(form) {
  const text = form.elements.text.value.trim(), type = S.draft.type;
  if (!text) { form.elements.text.focus(); return; }
  const c = { id: nextId++, type, title: text, when: 'Just now', fresh: nextId };
  if (type === 'deadline') Object.assign(c, { due: form.elements.due.value || inDays(1), subject: 'Personal', remind: 'day' });
  if (type === 'link') { try { c.url = new URL(/^https?:/i.test(text) ? text : 'https://' + text).hostname; } catch { c.url = ''; } }
  db.items.push(c);
  S.draft = { text: '', type: 'thought', due: inDays(1), auto: true };
  const fromSheet = sheetKind === 'capture';
  if (fromSheet) { sheetKind = null; over.innerHTML = ''; screenEl.inert = false; }
  changed();
  toast(`${TYPES[type]} saved${S.online ? '' : ' on this device'}`);
  if (!fromSheet) $('#cap-inline')?.focus();
}
const acts = {
  search: searchSheet,
  capture: b => captureSheet(b.dataset.kind),
  kind: b => { S.draft.auto = false; setKind(b.dataset.kind); },
  open: b => cardSheet(b.dataset.id),
  close: closeSheet,
  home: () => { S.project = null; render(); },
  project: b => { sheetKind = null; over.innerHTML = ''; screenEl.inert = false; S.project = b.dataset.id; S.boardMode = null; render(); },
  mode: b => { S.boardMode = b.dataset.mode; render(); },
  step: b => { const s = project(S.project).steps[b.dataset.i]; s[1] = s[1] ? 0 : 1; changed(); $(`[data-act=step][data-i="${b.dataset.i}"]`)?.focus(); },
  addcard: () => {
    const w = $('.canvas-wrap'), c = { id: nextId++, type: 'note', title: '', when: 'Just now', project: S.project, x: Math.round(w.scrollLeft + 250), y: Math.round(w.scrollTop + 190) };
    db.items.push(c); changed(); cardSheet(c.id, true);
  },
  retype: b => {
    const c = item(b.dataset.id); c.type = b.dataset.kind;
    if (c.type === 'deadline') { c.due ||= inDays(1); c.subject ||= 'Personal'; c.remind ||= 'day'; }
    if (c.type === 'link') c.url ||= '';
    changed(); cardSheet(c.id); $(`[data-act=retype][data-kind=${c.type}]`, over).focus();
  },
  done: b => { const u = snap(), c = item(b.dataset.id); c.done = true; if (sheetKind) closeSheet(); changed(); toast(`Done: ${c.title}`, u); },
  delete: b => { const u = snap(), c = item(b.dataset.id); db.items = db.items.filter(i => i !== c); closeSheet(); changed(); toast('Card deleted', u); },
  undo: () => { if (undoDb) db = JSON.parse(undoDb); toastEl.innerHTML = ''; changed(); },
  nclose: () => { notifEl.innerHTML = ''; },
};
device.addEventListener('click', e => {
  const b = e.target.closest('[data-act]'); if (!b) return;
  if (b.closest('#notif') && b.dataset.act !== 'nclose') notifEl.innerHTML = '';
  acts[b.dataset.act]?.(b);
});
device.addEventListener('submit', e => { e.preventDefault(); if (e.target.dataset.form === 'capture') saveCapture(e.target); });
device.addEventListener('input', e => {
  const t = e.target;
  if (t.id === 'q') { $('#hits').innerHTML = results(t.value); return; }
  if (t.name === 'text') { S.draft.text = t.value; if (S.draft.auto) setKind(looksLikeLink(t.value) ? 'link' : 'thought'); return; }
  if (t.closest('.capture') && t.name === 'due') { S.draft.due = t.value; return; }
  const box = t.closest('[data-card]');
  if (box) { const c = item(box.dataset.card); if (t.name === 'due' && !t.value) return; c[t.name] = t.value; if (t.name === 'project' && t.value && c.x == null) { c.x = 300; c.y = 180; } }
});
device.addEventListener('change', e => { if (e.target.closest('[data-card]')) changed(); });
document.addEventListener('keydown', e => {
  if (e.key === 'Escape') { if (sheetKind) closeSheet(); else if (S.project) acts.home(); return; }
  if (e.key === 'Enter' && !e.shiftKey && e.target.name === 'text') { e.preventDefault(); saveCapture(e.target.form); return; }
  if (e.key === 'Tab' && sheetKind) {
    const f = [...over.querySelectorAll('button,input,select,textarea')].filter(x => x.offsetParent), a = f[0], z = f[f.length - 1];
    if (e.shiftKey && document.activeElement === a) { e.preventDefault(); z.focus(); } else if (!e.shiftKey && document.activeElement === z) { e.preventDefault(); a.focus(); }
    return;
  }
  const pin = e.target.closest?.('[data-pin]');
  if (pin) {
    if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); cardSheet(pin.dataset.pin); return; }
    const mv = { ArrowLeft: [-16, 0], ArrowRight: [16, 0], ArrowUp: [0, -16], ArrowDown: [0, 16] }[e.key];
    if (mv && $('.canvas.board')) { e.preventDefault(); const c = item(pin.dataset.pin); place(pin, c, (c.x ?? 60) + mv[0], (c.y ?? 60) + mv[1]); }
  }
});

/* ---------- dragging cards on the pinboard ---------- */
function place(el, c, x, y) {
  const cv = $('.canvas');
  c.x = Math.max(8, Math.min(x, cv.offsetWidth - el.offsetWidth - 8)); c.y = Math.max(8, Math.min(y, cv.offsetHeight - el.offsetHeight - 8));
  el.style.left = c.x + 'px'; el.style.top = c.y + 'px';
}
device.addEventListener('pointerdown', e => {
  const el = e.target.closest('[data-pin]'); if (!el || e.button) return;
  const c = item(el.dataset.pin), board = !!$('.canvas.board'), sx = e.clientX, sy = e.clientY, ox = c.x ?? 60, oy = c.y ?? 60; let moved = false;
  if (board) el.setPointerCapture(e.pointerId);
  const mv = ev => {
    if (Math.hypot(ev.clientX - sx, ev.clientY - sy) > 5) moved = true;
    if (moved && board) { el.classList.add('drag'); place(el, c, ox + ev.clientX - sx, oy + ev.clientY - sy); }
  };
  const end = ev => {
    el.removeEventListener('pointermove', mv); el.removeEventListener('pointerup', end); el.removeEventListener('pointercancel', end);
    el.classList.remove('drag');
    if (ev.type === 'pointercancel') return;
    if (!moved) { el.focus(); cardSheet(c.id); }
    else if (board) { db.items.push(db.items.splice(db.items.indexOf(c), 1)[0]); changed(); }
  };
  el.addEventListener('pointermove', mv); el.addEventListener('pointerup', end); el.addEventListener('pointercancel', end);
});

/* ---------- mockup bar ---------- */
$('.bar').addEventListener('click', e => {
  const b = e.target.closest('button'); if (!b) return;
  if (b.dataset.look) S.look = b.dataset.look;
  if (b.dataset.view) { S.view = b.dataset.view; S.boardMode = null; }
  if (b.dataset.net) {
    const on = b.dataset.net === 'on';
    if (on && !S.online) { S.syncing = S.waiting > 0; if (S.syncing) setTimeout(() => { S.syncing = false; S.waiting = 0; render(); toast('Synced. Your laptop and phone now match.'); }, 1100); }
    S.online = on;
  }
  if (b.id === 'showReminder') {
    S.view = 'phone';
    const d = nextUp();
    if (d) notifEl.innerHTML = `<div class="notif"><span class="n-ic">${ic.bell}</span><div><b>${esc(d.title)}</b><p>${dueSentence(d.due).replace(/^d/, 'D')}</p></div>
      <div class="n-act"><button data-act="done" data-id="${d.id}">Mark as done</button><button data-act="open" data-id="${d.id}">Open</button><button data-act="nclose">Dismiss</button></div></div>`;
  }
  render();
});
setInterval(() => { const c = $('#clock'); if (c) c.textContent = clock(); }, 5000);
addEventListener('resize', () => { if (S.project && !sheetKind) render(); });
render();
