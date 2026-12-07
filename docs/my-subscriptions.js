const catalog = [
  { id: 'netflix', name: '넷플릭스', guide: 0, mark: 'N', icon: 'https://assets.nflxext.com/us/ffe/siteui/common/icons/nficon2023.ico', plans: [
    { name: '스탠다드', amount: 13500, cycle: 'month' }, { name: '프리미엄', amount: 17000, cycle: 'month' }
  ] },
  { id: 'melon', name: '멜론', guide: 7, mark: 'M', icon: 'https://www.melon.com/favicon.ico', plans: [
    { name: '스트리밍 이용권', amount: 10900, cycle: 'month' }, { name: '다운로드 이용권', amount: 12900, cycle: 'month' }
  ] },
  { id: 'tving', name: '티빙', guide: 6, mark: 'T', icon: 'https://www.tving.com/favicon.ico', plans: [
    { name: '베이직 · 연간', amount: 99000, cycle: 'year' }, { name: '스탠다드 · 월간', amount: 13500, cycle: 'month' }
  ] },
  { id: 'naver', name: '네이버플러스 멤버십', guide: 12, mark: 'N+', plans: [
    { name: '월간 멤버십', amount: 4900, cycle: 'month', bundle: ['쇼핑 적립', '디지털 콘텐츠 선택 혜택'] },
    { name: '연간 멤버십', amount: 46800, cycle: 'year', bundle: ['쇼핑 적립', '디지털 콘텐츠 선택 혜택'] }
  ] },
  { id: 'wavve', name: '웨이브', guide: 3, mark: 'W', plans: [
    { name: '베이직', amount: 7900, cycle: 'month' }
  ] }
];
const byId = new Map(catalog.map(service => [service.id, service]));
const $ = selector => document.querySelector(selector);
const money = n => new Intl.NumberFormat('ko-KR', { maximumFractionDigits: 0 }).format(n) + '원';
const MONTH = 'month';
let subscriptions = [];
let filter = 'active';
let analysisId = null;
let editId = null;
let picked = 'netflix';
let mode = 'catalog';
let connection = false;
let pendingAlarm = null;
let preferences = { email: false, address: '', kakao: false, phone: '', consent: false, linked: false, lead: '3' };
const hasChannel = () => preferences.email || preferences.kakao;

function notify(message) {
  $('#toast').textContent = message;
  $('#toast').classList.add('show');
  clearTimeout(notify.timer);
  notify.timer = setTimeout(() => $('#toast').classList.remove('show'), 2500);
}
function icon(item) {
  const service = byId.get(item.service);
  return '<span class="icon" aria-hidden="true">' +
    (service?.icon ? '<img src="' + service.icon + '" alt="">' : service?.mark || item.name[0]) + '</span>';
}
function bindIcons() {
  document.querySelectorAll('.icon img').forEach(image => image.addEventListener('error', () => image.replaceWith('•'), { once: true }));
}
function fullDate(value) {
  const [year, month, day] = value.split('-');
  return year + '.' + month + '.' + day;
}
function monthCost(item) {
  return item.cycle === 'year' ? item.amount / 12 : item.amount;
}
function activeItems() {
  return subscriptions.filter(item => !item.ended);
}
function guide(item) {
  const index = byId.get(item.service)?.guide;
  return index === undefined ? null : 'subscription-atlas.html#service/' + index;
}

function render() {
  const active = activeItems();
  const monthly = active.reduce((sum, item) => sum + monthCost(item), 0);
  $('#monthly').textContent = money(monthly);
  $('#annual').textContent = '연 ' + money(monthly * 12);
  $('#active-count').textContent = active.length + '개 이용 중';
  const next = [...active].sort((a, b) => a.date.localeCompare(b.date))[0];
  $('#nearest').innerHTML = next
    ? '<h3>' + fullDate(next.date) + '</h3><div class="next-item"><span>' + escapeText(next.name) +
      '</span><b>' + money(next.amount) + '</b></div><p>등록한 실제 청구 금액</p>'
    : '<p>예정된 결제가 없어요.</p>';
  $('#channels').textContent = hasChannel()
    ? [preferences.email ? '이메일' : '', preferences.kakao ? '카카오톡' : ''].filter(Boolean).join(' · ') + ' / 결제 ' + preferences.lead + '일 전'
    : '수신 채널 설정 필요';
  $('#connection-status').textContent = connection ? '휴대폰 연결 상태 예시 · 최근 30일' : '연결된 기기가 없어요.';
  $('#connect').textContent = connection ? '연결 범위 확인 →' : '기기 연결 안내 →';
  $('#list-count').textContent = active.length + '개 이용 중';
  document.querySelectorAll('[data-filter]').forEach(button => button.setAttribute('aria-pressed', String(button.dataset.filter === filter)));
  renderRows();
  renderAnalysis();
  bindIcons();
}
function escapeText(value) {
  return String(value).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
}
function renderRows() {
  const rows = subscriptions.filter(item => item.ended === (filter === 'ended'));
  const order = $('#sort').value;
  rows.sort((a, b) => (order === 'high' ? b.amount - a.amount : order === 'low' ? a.amount - b.amount : a.date.localeCompare(b.date)) || a.name.localeCompare(b.name, 'ko'));
  if (!rows.length) {
    $('#rows').innerHTML = filter === 'ended'
      ? '<div class="empty-box"><h3>해지 완료 기록이 없어요</h3><p>직접 해지한 구독을 완료로 표시하면 여기에 남아요.</p></div>'
      : '<div class="empty-box"><h3>첫 구독을 등록해 보세요</h3><p>실제로 이용하는 서비스와 다음 결제일을 남겨 주세요.</p><button class="primary" data-empty-add>첫 구독 등록하기</button><div class="empty-options"><button data-direct>내 구독에 직접 등록</button><a href="subscription-atlas.html#request">서비스 추가 요청 ↗</a></div>' +
        (!subscriptions.length ? '<button class="sample" data-sample>채워진 화면 예시 보기</button>' : '') + '</div>';
    return;
  }
  $('#rows').innerHTML = rows.map(item => {
    const url = guide(item);
    return '<article class="sub-row" data-id="' + item.id + '"><div class="service-info"><div class="name">' +
      icon(item) + '<span>' + escapeText(item.name) + '</span></div><p>' + escapeText(item.plan) +
      (item.custom ? ' · 직접 등록' : '') + '</p>' +
      (item.bundle?.length ? '<p>묶음 포함 · ' + item.bundle.map(escapeText).join(', ') + '</p>' : '') +
      (url ? '<a href="' + url + '">해지·환불 안내 ↗</a>' : '') + '</div><div><div class="next-date">' +
      (item.ended ? '해지 완료' : fullDate(item.date)) + '</div><div class="route">' +
      (item.ended ? '다음 결제 없음' : escapeText(item.route)) + '</div></div><div class="amount">' +
      (item.ended ? '—' : money(item.amount)) + '<small>' + (item.ended ? '총액에서 제외' : (item.cycle === 'year' ? '연간 결제 · 월 환산 ' + money(monthCost(item)) : '매월 결제')) + '</small></div>' +
      '<div class="alarm">' + (item.ended ? '<span class="off">알림 꺼짐</span>' :
        '<span>' + (item.alarm ? (hasChannel() ? '알림 켬' : '채널 필요') : '알림 끔') + '</span><button class="toggle" role="switch" aria-checked="' +
        item.alarm + '" aria-label="' + escapeText(item.name) + ' 결제 알림" data-alarm></button>') +
      '</div><details class="row-menu"><summary aria-label="' + escapeText(item.name) + ' 관리 메뉴">⋮</summary><div class="actions-menu">' +
      (item.ended ? '' : '<button data-edit>정보 수정</button><button data-end>해지 완료 표시</button>') +
      '<button data-delete>기록 삭제</button></div></details></article>';
  }).join('');
}

function renderAnalysis() {
  const active = activeItems();
  if (!active.some(item => item.id === analysisId)) analysisId = active[0]?.id || null;
  if (!active.length) {
    $('#analysis-body').innerHTML = '<p class="analysis-empty">구독을 등록하면 서비스별 분석을 확인할 수 있어요.</p>';
    return;
  }
  const item = active.find(entry => entry.id === analysisId);
  const usage = item.usage;
  const complete = usage && usage.blocks !== null;
  const title = !complete ? '사용 정보가 더 필요해요' : usage.needs || usage.blocks > 0
    ? '현재 요금제의 한도와 기능을 비교해 보세요' : '현재 요금제가 잘 맞아요';
  const explanation = !complete ? '사용 시간과 이용 중 불편했던 점을 알려주면 현재 요금제를 검토할 수 있어요.'
    : usage.needs || usage.blocks > 0 ? '입력한 이용 제한과 필요한 기능을 바탕으로 상위 요금제의 추가 기능과 비용을 확인해 보세요. 실제 변경 제안에는 확인된 요금제 조건이 필요해요.'
    : '현재 기능으로 충분하고 이용 한도에 불편이 없다고 입력했어요. 지금 요금제를 유지할 근거가 있어요.';
  $('#analysis-body').innerHTML = '<div class="analysis-selector"><label>서비스 선택<select id="analysis-service">' +
    active.map(entry => '<option value="' + entry.id + '"' + (entry.id === analysisId ? ' selected' : '') + '>' +
      escapeText(entry.name) + '</option>').join('') + '</select></label><small>선택한 서비스만 표시</small></div>' +
    '<div class="analysis-result"><div class="usage-facts"><div class="fact"><small>최근 30일 사용량</small><strong>' +
    (usage?.hours !== null && usage?.hours !== undefined ? usage.hours + '시간' : '입력 필요') + '</strong><small>' +
    (usage?.source || '직접 입력 또는 기기 연결 후 보완') + '</small></div><div class="fact"><small>필요 기능·이용 한도</small><strong>' +
    (!complete ? '입력 필요' : usage.needs ? escapeText(usage.feature || '추가 기능 필요') : usage.blocks > 0 ? '이용 제한 ' + usage.blocks + '회' : '현재 기능으로 충분') +
    '</strong><small>사용자 직접 입력</small></div></div><div class="fit"><b>' + title + '</b><p>' + explanation +
    '</p></div><div class="analysis-footer"><span>현재 월 환산 ' + money(monthCost(item)) +
    '</span><button class="secondary" id="edit-usage">사용 정보 수정</button></div><p class="source-note">AI 분석 화면 예시 · 사용 기록과 상품 정보를 확인해 판단합니다.</p></div>';
  $('#analysis-service').onchange = event => { analysisId = event.target.value; renderAnalysis(); };
  $('#edit-usage').onclick = openUsage;
}
function openSettings() {
  $('#email-on').checked = preferences.email;
  $('#email').value = preferences.address;
  $('#kakao-on').checked = preferences.kakao;
  $('#phone').value = preferences.phone;
  $('#kakao-consent').checked = preferences.consent;
  $('#lead').value = preferences.lead;
  $('#kakao-fields').hidden = !preferences.kakao;
  $('#kakao-state').textContent = preferences.linked ? '채널 연결 완료 예시' : '채널 연결 필요';
  $('#settings-error').textContent = '';
  $('#settings').showModal();
}
function updateChoices() {
  const term = $('#catalog-query').value.trim().toLowerCase();
  const found = catalog.filter(item => (item.name + item.id + item.plans.map(p => p.name).join('')).toLowerCase().includes(term));
  $('#choices').innerHTML = found.length ? found.map(service => '<button type="button" data-pick="' + service.id +
    '" aria-pressed="' + (service.id === picked) + '">' + service.name + '</button>').join('') :
    '<p class="help">목록에 없나요? 직접 등록하거나 <a href="subscription-atlas.html#request">추가 요청 ↗</a></p>';
}
function updatePlan(index = 0) {
  const service = byId.get(picked);
  $('#plan').innerHTML = service.plans.map((plan, i) => '<option value="' + i + '"' + (i === index ? ' selected' : '') + '>' + plan.name + '</option>').join('');
  updatePlanCost();
}
function updatePlanCost() {
  const plan = byId.get(picked).plans[Number($('#plan').value)];
  $('#plan-cost').textContent = money(plan.amount) + (plan.cycle === 'year' ? ' /년 · 월 환산 ' + money(plan.amount / 12) : ' /월') +
    (plan.bundle ? ' · 포함 혜택 ' + plan.bundle.join(', ') : '') + ' · 예시 요금';
}
function setMode(value) {
  mode = value;
  $('#catalog-fields').hidden = mode !== 'catalog';
  $('#custom-fields').hidden = mode !== 'custom';
  $('#custom-name').required = mode === 'custom';
  $('#custom-price').required = mode === 'custom';
  document.querySelectorAll('[data-mode]').forEach(button => button.setAttribute('aria-pressed', String(button.dataset.mode === mode)));
}
function openEditor(id = null, direct = false, preferred = 'netflix') {
  const item = subscriptions.find(entry => entry.id === id);
  editId = id;
  $('#edit-form').reset();
  $('#editor-title').textContent = item ? '구독 정보 수정' : '구독 등록';
  $('#form-error').textContent = '';
  picked = item?.service || preferred;
  setMode(item?.custom || direct ? 'custom' : 'catalog');
  $('#catalog-query').value = '';
  updateChoices();
  updatePlan(item?.planIndex || 0);
  $('#custom-name').value = item?.name || '';
  $('#custom-price').value = item?.amount ?? '';
  $('#custom-cycle').value = item?.cycle || MONTH;
  $('#next-date').value = item?.date || '';
  $('#route').value = item?.route || '서비스 직접 결제';
  $('#remind').checked = item?.alarm || false;
  $('#route-help').hidden = $('#route').value !== '모름/기타';
  $('#no-channel').hidden = !$('#remind').checked || hasChannel();
  $('#editor').showModal();
}
function requestAlarm(item) {
  if (!item.alarm && !hasChannel()) {
    pendingAlarm = item.id;
    openSettings();
    return;
  }
  item.alarm = !item.alarm;
  render();
  notify(item.alarm ? '결제 알림을 켰어요.' : '결제 알림을 껐어요.');
}
function confirmation(item, deleting) {
  document.querySelectorAll('.row-menu[open]').forEach(menu => menu.removeAttribute('open'));
  $('#confirm-title').textContent = deleting ? '구독 기록을 삭제할까요?' : '서비스에서 해지를 완료했나요?';
  $('#confirm-text').textContent = deleting
    ? item.name + ' 기록을 삭제해도 실제 구독은 해지되지 않아요. 결제를 멈추려면 결제처에서 해지해야 해요.'
    : item.name + '을 결제처에서 직접 해지한 뒤 표시해 주세요. 완료로 표시하면 총액과 결제 예정에서 제외하고 알림을 꺼요. 기록은 남겨요.';
  $('#confirm-action').textContent = deleting ? '기록 삭제' : '해지 완료로 기록';
  $('#confirm-action').onclick = () => {
    if (deleting) subscriptions = subscriptions.filter(entry => entry.id !== item.id);
    else { item.ended = true; item.alarm = false; }
    $('#confirm').close();
    render();
    notify(deleting ? '구독 기록을 삭제했어요.' : '해지 완료로 기록했어요.');
  };
  $('#confirm').showModal();
}
function openUsage() {
  const item = subscriptions.find(entry => entry.id === analysisId);
  const usage = item.usage;
  $('#usage-name').textContent = item.name;
  $('#hours').value = usage?.hours ?? '';
  $('#blocks').value = usage?.blocks ?? '';
  $('#needs').checked = usage?.needs || false;
  $('#feature').value = usage?.feature || '';
  $('#usage').showModal();
}
function demo() {
  subscriptions = [
    { id: 'demo-melon', service: 'melon', name: '멜론', plan: '스트리밍 이용권', planIndex: 0, amount: 10900, cycle: MONTH, date: '2026-12-08', route: 'Google Play', alarm: true, ended: false },
    { id: 'demo-netflix', service: 'netflix', name: '넷플릭스', plan: '스탠다드', planIndex: 0, amount: 13500, cycle: MONTH, date: '2026-12-12', route: '서비스 직접 결제', alarm: true, ended: false,
      usage: { hours: 9.3, blocks: 0, needs: false, feature: '', source: '휴대폰 측정 예시 · TV·PC 사용 미포함' } },
    { id: 'demo-tving', service: 'tving', name: '티빙', plan: '베이직 · 연간', planIndex: 0, amount: 99000, cycle: 'year', date: '2027-01-02', route: '서비스 직접 결제', alarm: false, ended: false },
    { id: 'demo-naver', service: 'naver', name: '네이버플러스 멤버십', plan: '월간 멤버십', planIndex: 0, amount: 4900, cycle: MONTH, date: '2026-12-20', route: '서비스 직접 결제', alarm: true, ended: false, bundle: ['쇼핑 적립', '디지털 콘텐츠 선택 혜택'] },
    { id: 'demo-old', service: 'wavve', name: '웨이브', plan: '베이직', planIndex: 0, amount: 7900, cycle: MONTH, date: '2026-11-30', route: 'App Store', alarm: false, ended: true }
  ];
  preferences.email = true;
  preferences.address = 'user@example.com';
  connection = true;
  analysisId = 'demo-netflix';
  render();
}

$('#rows').addEventListener('click', event => {
  if (event.target.closest('[data-empty-add]')) return openEditor();
  if (event.target.closest('[data-direct]')) return openEditor(null, true);
  if (event.target.closest('[data-sample]')) return demo();
  const row = event.target.closest('[data-id]');
  if (!row) return;
  const item = subscriptions.find(entry => entry.id === row.dataset.id);
  if (event.target.closest('[data-alarm]')) requestAlarm(item);
  if (event.target.closest('[data-edit]')) openEditor(item.id);
  if (event.target.closest('[data-end]')) confirmation(item, false);
  if (event.target.closest('[data-delete]')) confirmation(item, true);
});
document.querySelectorAll('[data-filter]').forEach(button => button.onclick = () => { filter = button.dataset.filter; render(); });
$('#sort').onchange = renderRows;
$('#add').onclick = () => openEditor();
$('#catalog-query').oninput = updateChoices;
$('#choices').onclick = event => {
  const button = event.target.closest('[data-pick]');
  if (!button) return;
  picked = button.dataset.pick;
  updateChoices();
  updatePlan();
};
document.querySelectorAll('[data-mode]').forEach(button => button.onclick = () => setMode(button.dataset.mode));
$('#plan').onchange = updatePlanCost;
$('#route').onchange = () => { $('#route-help').hidden = $('#route').value !== '모름/기타'; };
$('#remind').onchange = () => { $('#no-channel').hidden = !$('#remind').checked || hasChannel(); };
$('#edit-form').onsubmit = event => {
  event.preventDefault();
  if ($('#remind').checked && !hasChannel()) {
    $('#form-error').textContent = '알림을 받을 채널을 먼저 설정해 주세요.';
    return;
  }
  const custom = mode === 'custom';
  const name = custom ? $('#custom-name').value.trim() : byId.get(picked).name;
  const amount = custom ? $('#custom-price').valueAsNumber : byId.get(picked).plans[Number($('#plan').value)].amount;
  if (!name || !Number.isFinite(amount)) { $('#form-error').textContent = '서비스 이름과 청구 금액을 확인해 주세요.'; return; }
  const previous = subscriptions.find(entry => entry.id === editId);
  const planIndex = Number($('#plan').value);
  const plan = custom ? null : byId.get(picked).plans[planIndex];
  const item = {
    id: editId || crypto.randomUUID(), service: custom ? null : picked, name, planIndex,
    plan: custom ? ($('#custom-cycle').value === 'year' ? '연간 직접 등록' : '월간 직접 등록') : plan.name,
    amount, cycle: custom ? $('#custom-cycle').value : plan.cycle,
    date: $('#next-date').value, route: $('#route').value, alarm: $('#remind').checked, ended: false, custom,
    bundle: plan?.bundle, usage: previous?.service === (custom ? null : picked) ? previous?.usage : undefined
  };
  if (previous) subscriptions = subscriptions.map(entry => entry.id === editId ? item : entry);
  else subscriptions.push(item);
  filter = 'active';
  $('#editor').close();
  render();
  notify(previous ? '구독 정보를 수정했어요.' : '내 구독에 등록했어요.');
};
$('#account').onclick = openSettings;
$('#notification-settings').onclick = openSettings;
$('#configure-from-editor').onclick = openSettings;
$('#kakao-on').onchange = () => { $('#kakao-fields').hidden = !$('#kakao-on').checked; };
$('#kakao-link').onclick = () => { preferences.linked = true; $('#kakao-state').textContent = '채널 연결 완료 예시'; };
$('#settings-form').onsubmit = event => {
  event.preventDefault();
  const email = $('#email-on').checked;
  const kakao = $('#kakao-on').checked;
  if (email && !$('#email').value.trim()) { $('#settings-error').textContent = '알림 받을 이메일을 입력해 주세요.'; return; }
  if (kakao && (!$('#phone').value.trim() || !$('#kakao-consent').checked || !preferences.linked)) {
    $('#settings-error').textContent = '휴대폰 번호, 수신 동의와 채널 연결을 확인해 주세요.'; return;
  }
  preferences = { email, address: $('#email').value, kakao, phone: $('#phone').value, consent: $('#kakao-consent').checked, linked: preferences.linked, lead: $('#lead').value };
  const pending = subscriptions.find(item => item.id === pendingAlarm);
  if (pending && hasChannel()) pending.alarm = true;
  pendingAlarm = null;
  $('#settings').close();
  $('#no-channel').hidden = !$('#remind').checked || hasChannel();
  render();
  notify('알림 설정을 저장했어요.');
};
$('#settings').addEventListener('close', () => { pendingAlarm = null; });
$('#connect').onclick = () => $('#connection').showModal();
$('#mock-connect').onclick = () => { connection = true; $('#connection').close(); render(); notify('기기 연결 예시를 표시했어요.'); };
$('#usage-form').onsubmit = event => {
  event.preventDefault();
  const item = subscriptions.find(entry => entry.id === analysisId);
  const hours = $('#hours').value === '' ? null : $('#hours').valueAsNumber;
  const blocks = $('#blocks').value === '' ? null : $('#blocks').valueAsNumber;
  item.usage = { hours, blocks, needs: $('#needs').checked, feature: $('#feature').value.trim(), source: '사용자 직접 입력 · 최근 30일' };
  $('#usage').close();
  renderAnalysis();
  notify('사용 정보를 반영했어요.');
};
document.querySelectorAll('[data-close]').forEach(button => button.onclick = () => document.getElementById(button.dataset.close).close());
render();

const requestedDomain = new URLSearchParams(location.search).get('service');
const domainServices = { 'netflix.com': 'netflix', 'melon.com': 'melon', 'tving.com': 'tving', 'naver.com': 'naver', 'wavve.com': 'wavve' };
if (domainServices[requestedDomain]) openEditor(null, false, domainServices[requestedDomain]);
