const catalog = [
  { id: 'netflix', name: '넷플릭스', keywords: 'Netflix netflix.com', mark: 'N', tint: '#f8eced', icon: 'https://assets.nflxext.com/us/ffe/siteui/common/icons/nficon2023.ico', plans: [
    { name: '광고형 스탠다드', price: 7000 },
    { name: '스탠다드', price: 13500 },
    { name: '프리미엄', price: 17000 }
  ] },
  { id: 'melon', name: '멜론', keywords: 'Melon melon.com', mark: 'M', tint: '#eaf8ef', icon: 'https://www.melon.com/favicon.ico', plans: [
    { name: '스트리밍 이용권', price: 10900 },
    { name: '다운로드 이용권', price: 12900 }
  ] },
  { id: 'tving', name: '티빙', keywords: 'TVING tving.com', mark: 'T', tint: '#fcebef', icon: 'https://www.tving.com/favicon.ico', plans: [
    { name: '베이직 · 월간', price: 9500 },
    { name: '베이직 · 연간', price: 99000, annual: true },
    { name: '스탠다드 · 월간', price: 13500 }
  ] },
  { id: 'disney', name: '디즈니+', keywords: 'Disney Plus disneyplus.com', mark: 'D+', tint: '#eaf0fa', icon: 'https://www.disneyplus.com/favicon.ico', plans: [
    { name: '스탠다드 · 월간', price: 9900 },
    { name: '스탠다드 · 연간', price: 99000, annual: true },
    { name: '프리미엄 · 월간', price: 13900 }
  ] },
  { id: 'spotify', name: '스포티파이', keywords: 'Spotify spotify.com', mark: 'S', tint: '#eaf8ef', icon: 'https://open.spotifycdn.com/cdn/images/favicon.0f31d2ea.ico', plans: [
    { name: '개인', price: 11900 },
    { name: '듀오', price: 16400 }
  ] },
  { id: 'youtube', name: '유튜브', keywords: 'YouTube Premium youtube.com 유튜브 프리미엄', mark: 'YT', tint: '#faeeed', icon: 'https://www.youtube.com/s/desktop/12d6b690/img/favicon_144x144.png', plans: [
    { name: '프리미엄', price: 14900 },
    { name: '뮤직 프리미엄', price: 11990 }
  ] },
  { id: 'wavve', name: '웨이브', keywords: 'Wavve wavve.com', mark: 'W', tint: '#eef0ff', icon: 'https://www.wavve.com/favicon.ico', plans: [
    { name: '베이직', price: 7900 },
    { name: '스탠다드', price: 10900 }
  ] },
  { id: 'naver', name: '네이버플러스 멤버십', keywords: 'Naver Plus naver.com 네이버 플러스', mark: 'N+', tint: '#eaf8ef', plans: [
    { name: '멤버십 · 월간', price: 4900 },
    { name: '멤버십 · 연간', price: 46800, annual: true }
  ] },
  { id: 'coupang', name: '쿠팡 와우', keywords: 'Coupang Wow coupang.com', mark: 'C', tint: '#fcf2e9', plans: [
    { name: '와우 멤버십', price: 7890 }
  ] },
  { id: 'millie', name: '밀리의 서재', keywords: 'Millie millie.co.kr 밀리의서재', mark: '밀', tint: '#fcf4df', plans: [
    { name: '전자책 · 월간', price: 11900 },
    { name: '전자책 · 연간', price: 99900, annual: true }
  ] }
];

const byId = new Map(catalog.map(service => [service.id, service]));
const selected = new Map();
const query = document.querySelector('#service-query');
const matches = document.querySelector('#matches');
const selection = document.querySelector('#selection');
const status = document.querySelector('#status');
const budget = document.querySelector('#budget-limit');
const analysis = document.querySelector('#analysis');
const calculate = document.querySelector('#calculate');
const usageList = document.querySelector('#usage-list');
const loadDemo = document.querySelector('#load-demo');
const number = new Intl.NumberFormat('ko-KR', { maximumFractionDigits: 0 });
const won = amount => number.format(amount) + '원';
const atAnnual = plan => plan.price * (plan.annual ? 1 : 12);
const atMonthly = plan => atAnnual(plan) / 12;

const linkedService = new URLSearchParams(location.search).get('service');
const suggested = catalog.find(service => service.keywords.split(' ').includes(linkedService));
if (suggested) selected.set(suggested.id, { planIndex: 0, uses: null, target: null });

function mark(service) {
  return '<span class="icon" aria-hidden="true" style="background:' + service.tint + '">' +
    (service.icon ? '<img src="' + service.icon + '" alt="">' : service.mark) + '</span>';
}

function attachIconFallback(container) {
  container.querySelectorAll('.icon img').forEach(image => {
    const fallback = () => {
      const owner = image.closest('[data-service]');
      if (owner) image.replaceWith(byId.get(owner.dataset.service).mark);
    };
    image.addEventListener('error', fallback, { once: true });
    if (image.complete && image.naturalWidth === 0) fallback();
  });
}

function searchKey(value) {
  return value.normalize('NFKC').toLowerCase().replace(/\s+/g, '');
}

function renderMatches() {
  const term = searchKey(query.value.trim());
  matches.hidden = !term;
  if (!term) {
    matches.replaceChildren();
    return;
  }

  const found = catalog.filter(service =>
    searchKey(service.name + ' ' + service.keywords + ' ' + service.plans.map(plan => plan.name).join(' ')).includes(term)
  );
  matches.innerHTML = found.length ? found.map(service =>
    '<div class="match" data-service="' + service.id + '">' +
    mark(service) + '<span class="name"><span>' + service.name + '</span></span>' +
    '<button type="button" data-add="' + service.id + '" aria-label="' + service.name + ' 추가"' +
    (selected.has(service.id) ? ' disabled>추가됨' : '>＋ 추가') + '</button></div>'
  ).join('') : '<div class="match"><p>일치하는 서비스가 없어요. 앱 이름이나 다른 이름으로 검색해 보세요.</p></div>';
  attachIconFallback(matches);
  status.textContent = found.length ? found.length + '개 검색 결과' : '검색 결과가 없어요.';
}

function readEntry(id, item) {
  const service = byId.get(id);
  return { service, plan: service.plans[item.planIndex] };
}

function renderSelection() {
  document.querySelector('#selection-count').textContent = selected.size + '개';
  loadDemo.hidden = selected.size > 0;
  selection.innerHTML = selected.size ? [...selected].map(([id, item]) => {
    const { service, plan } = readEntry(id, item);
    const options = service.plans.map((opt, index) =>
      '<option value="' + index + '"' + (index === item.planIndex ? ' selected' : '') + '>' +
      opt.name + '</option>'
    ).join('');
    return '<article class="subscription" data-service="' + id + '"><div class="name">' + mark(service) +
      '<span>' + service.name + '</span></div><select class="plan" data-plan="' + id + '" aria-label="' +
      service.name + ' 요금제">' + options + '</select><span class="charge">' + won(plan.price) +
      '<small>/' + (plan.annual ? '연' : '월') + '</small></span>' +
      '<button class="remove" type="button" data-remove="' + id + '" aria-label="' + service.name +
      ' 제거">×</button></article>';
  }).join('') : '<p class="empty"><strong>아직 선택한 구독이 없어요</strong>검색에서 서비스를 추가해 보세요.</p>';
  attachIconFallback(selection);
}

function annualTotal() {
  return [...selected].reduce((sum, [id, item]) => sum + atAnnual(readEntry(id, item).plan), 0);
}

function renderBudget(monthly) {
  const limit = budget.valueAsNumber;
  const hasLimit = Number.isSafeInteger(limit) && limit > 0 && limit <= 1000000000;
  const progress = document.querySelector('#budget-progress');
  progress.hidden = !hasLimit;
  if (!hasLimit) return;

  const meter = document.querySelector('#budget-meter');
  const state = document.querySelector('#budget-state');
  const over = monthly > limit;
  const ratio = Math.round(monthly / limit * 100);
  const difference = Math.abs(monthly - limit);
  meter.value = Math.min(100, ratio);
  meter.setAttribute('aria-label', '월 예산 사용률 ' + ratio + '%');
  meter.classList.toggle('over', over);
  state.classList.toggle('over', over);
  document.querySelector('#budget-usage').textContent = '예산의 ' + ratio + '%';
  state.textContent = difference === 0 ? '예산 한도 도달' : (over ? '예산 ' + won(difference) + ' 초과' : won(difference) + ' 남음');
}

function periodTile(label, amount, note) {
  return '<div class="period"><span>' + label + '</span><strong>' + won(amount) + '</strong><small>' + note + '</small></div>';
}

function usageAnswer(id, output) {
  const item = selected.get(id);
  const monthly = atMonthly(readEntry(id, item).plan);
  output.replaceChildren();
  if (!item.uses && !item.target) {
    output.textContent = '횟수나 목표 금액을 입력하세요.';
    return;
  }
  if (item.uses) {
    const perUse = document.createElement('strong');
    perUse.textContent = '예상 1회 비용 ' + won(monthly / item.uses);
    output.append(perUse);
  }
  if (item.target) {
    const threshold = document.createElement('span');
    threshold.textContent = '월 ' + number.format(Math.ceil(monthly / item.target)) + '회 이상이면 1회 ' + won(item.target) + ' 이하';
    output.append(threshold);
  }
}

function renderUsage() {
  usageList.innerHTML = [...selected].map(([id, item]) => {
    const { service } = readEntry(id, item);
    return '<div class="usage-row" data-service="' + id + '"><div class="name">' + mark(service) + '<span>' +
      service.name + '</span></div><label><span class="field-label">예상 월 이용 횟수</span>' +
      '<span class="number-field"><input type="number" min="1" max="100000" step="1" value="' +
      (item.uses || '') + '" data-usage="uses" aria-label="' + service.name +
      ' 예상 월 이용 횟수" inputmode="numeric"><span>회</span></span></label>' +
      '<label><span class="field-label">목표 1회 비용</span><span class="number-field">' +
      '<input type="number" min="1" max="1000000000" step="1" value="' + (item.target || '') +
      '" data-usage="target" aria-label="' + service.name +
      ' 목표 1회 비용" inputmode="numeric"><span>원</span></span></label>' +
      '<output class="usage-answer" aria-live="polite"></output></div>';
  }).join('');
  attachIconFallback(usageList);
  usageList.querySelectorAll('.usage-row').forEach(row => usageAnswer(row.dataset.service, row.querySelector('output')));
}

function renderTotals() {
  const annual = annualTotal();
  const monthly = annual / 12;
  document.querySelector('#monthly-total').innerHTML = number.format(monthly) + '<span>원</span>';
  document.querySelector('#total-caption').textContent = selected.size
    ? '선택한 구독 ' + selected.size + '개 · 연간 요금은 월로 환산'
    : '서비스를 추가하면 합계가 갱신돼요.';
  calculate.disabled = selected.size === 0;
  if (!selected.size) {
    analysis.hidden = true;
    calculate.setAttribute('aria-expanded', 'false');
  }
  renderBudget(monthly);
  if (!analysis.hidden) {
    document.querySelector('#periods').innerHTML = periodTile('월평균', monthly, '연간 예상 비용 ÷ 12') +
      periodTile('연간', annual, '선택한 요금제의 1년 비용') + periodTile('하루 평균', annual / 365, '연간 예상 비용 ÷ 365일');
  }
}

function renderList() {
  renderSelection();
  renderMatches();
  renderTotals();
  if (!analysis.hidden) renderUsage();
}

function add(id) {
  if (selected.has(id) || !byId.has(id)) return;
  selected.set(id, { planIndex: 0, uses: null, target: null });
  query.value = '';
  renderList();
  query.focus();
  status.textContent = byId.get(id).name + ' 추가됨';
}

query.addEventListener('input', renderMatches);
query.addEventListener('keydown', event => {
  const first = matches.querySelector('[data-add]:not(:disabled)');
  if (event.key === 'Enter' && first) {
    event.preventDefault();
    add(first.dataset.add);
  }
});
matches.addEventListener('click', event => {
  const choice = event.target.closest('[data-add]');
  if (choice) add(choice.dataset.add);
});
selection.addEventListener('click', event => {
  const button = event.target.closest('[data-remove]');
  if (!button) return;
  const id = button.dataset.remove;
  selected.delete(id);
  renderList();
  query.focus();
  status.textContent = byId.get(id).name + ' 제거됨';
});
selection.addEventListener('change', event => {
  const input = event.target.closest('[data-plan]');
  if (!input) return;
  const item = selected.get(input.dataset.plan);
  const index = Number(input.value);
  if (!item || !byId.get(input.dataset.plan).plans[index]) return;
  item.planIndex = index;
  const { plan } = readEntry(input.dataset.plan, item);
  input.closest('article').querySelector('.charge').innerHTML =
    won(plan.price) + '<small>/' + (plan.annual ? '연' : '월') + '</small>';
  renderTotals();
  if (!analysis.hidden) renderUsage();
});
budget.addEventListener('input', () => renderBudget(annualTotal() / 12));
calculate.addEventListener('click', () => {
  analysis.hidden = false;
  calculate.setAttribute('aria-expanded', 'true');
  renderTotals();
  renderUsage();
  document.querySelector('#analysis-title').focus({ preventScroll: true });
  analysis.scrollIntoView({ behavior: 'instant', block: 'start' });
});
usageList.addEventListener('input', event => {
  const input = event.target.closest('[data-usage]');
  if (!input) return;
  const row = input.closest('[data-service]');
  const item = selected.get(row.dataset.service);
  const value = input.valueAsNumber;
  item[input.dataset.usage] = Number.isSafeInteger(value) && value > 0 && value <= Number(input.max) ? value : null;
  usageAnswer(row.dataset.service, row.querySelector('output'));
});
loadDemo.addEventListener('click', () => {
  selected.set('netflix', { planIndex: 1, uses: 8, target: 1500 });
  selected.set('melon', { planIndex: 0, uses: 18, target: 700 });
  selected.set('tving', { planIndex: 1, uses: 6, target: 1200 });
  budget.value = '40000';
  renderList();
  query.focus();
  status.textContent = '예시 구독 3개 추가됨';
});

renderList();
