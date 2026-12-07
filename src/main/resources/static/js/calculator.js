(() => {
  const byId = id => document.getElementById(id);
  const search = byId('plan-search');
  const clear = byId('clear-plan-search');
  const searchResults = byId('service-search-results');
  const searchEmpty = byId('calc-search-empty');
  const list = byId('selected-plans');
  const budget = byId('calc-budget');
  const run = byId('calc-run');
  const results = byId('calc-results');
  const save = byId('calc-save');
  const saveCard = byId('calc-save-card');
  const fit = byId('calc-budget-fit');
  const money = new Intl.NumberFormat('ko-KR', {maximumFractionDigits: 0});
  // 서비스 id → {service, select, toggle, row}. toggle이 꺼지면 "빼 보기" 상태라 합계에서 뺀다
  const selected = new Map();
  let fitSuggestion = [];

  const services = [...searchResults.querySelectorAll('.calc-service-result')].map(card => ({
    card,
    button: card.querySelector('button'),
    id: card.dataset.serviceId,
    name: card.dataset.search,
    category: card.dataset.category || '기타',
    slug: card.dataset.slug,
    plans: [...card.querySelectorAll('template')].map(template => template.content.firstElementChild)
  }));

  // 목적격 조사: 한글 이름은 받침에 따라 을/를, 그 밖의 이름은 을(를)
  const objectParticle = word => {
    const code = word.charCodeAt(word.length - 1) - 0xAC00;
    if (code < 0 || code > 11171) return word + '을(를)';
    return word + (code % 28 ? '을' : '를');
  };

  const monthlyOf = option => {
    const value = Number(option.dataset.monthly);
    return option.dataset.monthly !== undefined && Number.isFinite(value) ? value : null;
  };

  function updateTotals() {
    const items = [...selected.values()];
    const included = items.filter(item => item.toggle.checked);
    const excluded = items.filter(item => !item.toggle.checked);
    const options = included.map(item => item.select.selectedOptions[0]);
    const costed = options.filter(option => monthlyOf(option) !== null);
    const monthly = costed.reduce((sum, option) => sum + monthlyOf(option), 0);
    const annual = monthly * 12;
    byId('selected-count').textContent = items.length + '개';
    byId('selected-empty').hidden = items.length > 0;
    byId('calc-month').textContent = money.format(monthly);
    byId('calc-total-caption').textContent = '포함한 구독 ' + options.length + '개'
      + (excluded.length ? ' · 뺀 구독 ' + excluded.length + '개' : '') + ' · 연간 요금은 월로 환산';
    byId('calc-warning').hidden = costed.length === options.length;
    byId('result-month').textContent = money.format(monthly) + '원';
    byId('result-year').textContent = money.format(annual) + '원';
    byId('result-day').textContent = money.format(annual / 365) + '원';
    run.disabled = !items.length;
    if (run.disabled) {
      results.hidden = true;
      run.setAttribute('aria-expanded', 'false');
    }

    updateSavings(excluded);
    updateBudget(monthly, included);
    updateCategories(included, monthly);

    // 저장 카드: 포함한 구독 중 원화 금액이 있는 것만 저장한다. 로그인 전이면 로그인 뒤 이 주소로 돌아온다
    const saveable = costed.filter(option => Number(option.value) > 0 && option.dataset.currency === 'KRW' && Number(option.dataset.amount) > 0);
    const params = new URLSearchParams();
    saveable.forEach(option => params.append('planIds', option.value));
    saveCard.hidden = saveable.length === 0;
    byId('calc-save-count').textContent = saveable.length;
    byId('calc-save-skipped').hidden = saveable.length === options.length;
    save.href = '/my/subscriptions/import?' + params;
  }

  // B. 빼 보기: 뺀 구독의 절약액과 해지 방법 링크
  function updateSavings(excluded) {
    const box = byId('calc-savings');
    box.hidden = excluded.length === 0;
    if (!excluded.length) return;
    const saved = excluded.reduce((sum, item) => sum + (monthlyOf(item.select.selectedOptions[0]) || 0), 0);
    byId('calc-savings-title').textContent = '뺀 구독 ' + excluded.length + '개';
    byId('calc-savings-amount').textContent = '월 ' + money.format(saved) + '원 · 연 ' + money.format(saved * 12) + '원 절약';
    const guides = byId('calc-savings-guides');
    guides.replaceChildren(...excluded.filter(item => item.service.slug).map(item => {
      const li = document.createElement('li');
      const link = document.createElement('a');
      link.href = '/guide/' + encodeURIComponent(item.service.slug);
      link.textContent = item.service.name + ' 해지 방법 보기 →';
      li.append(link);
      return li;
    }));
  }

  // 예산 막대와 C. 예산 맞추기 추천
  function updateBudget(monthly, included) {
    const limit = Number(budget.value);
    const percent = limit > 0 ? monthly / limit * 100 : 0;
    const difference = limit - monthly;
    byId('budget-meter').style.width = Math.min(percent, 100) + '%';
    byId('budget-meter').classList.toggle('over-budget', limit > 0 && difference < 0);
    byId('budget-result').textContent = limit > 0 ? '예산의 ' + Math.round(percent) + '%' : '예산을 입력하면 사용 비율을 확인할 수 있어요.';
    byId('budget-remaining').textContent = limit > 0
      ? money.format(Math.abs(difference)) + (difference < 0 ? '원 초과' : '원 남음') : '';

    fitSuggestion = limit > 0 && difference < 0 ? fewestToRemove(included, -difference) : [];
    fit.hidden = fitSuggestion.length === 0;
    if (!fitSuggestion.length) return;
    const saved = fitSuggestion.reduce((sum, item) => sum + monthlyOf(item.select.selectedOptions[0]), 0);
    byId('calc-budget-fit-text').textContent = '예산에 맞추려면 '
      + objectParticle(fitSuggestion.map(item => item.service.name).join(', ')) + ' 빼 보세요. 월 '
      + money.format(saved) + '원이 줄어 ' + money.format(limit - (monthly - saved)) + '원이 남아요.';
  }

  // 초과액 이상을 줄이는 조합 중 빼는 개수가 가장 적고, 같으면 덜 빼는(남는 돈이 적은) 조합
  function fewestToRemove(included, over) {
    const candidates = included.filter(item => monthlyOf(item.select.selectedOptions[0]) > 0);
    if (candidates.length > 15) return [];
    let best = null;
    for (let mask = 1; mask < 1 << candidates.length; mask++) {
      const pick = candidates.filter((_, i) => mask & (1 << i));
      const saved = pick.reduce((sum, item) => sum + monthlyOf(item.select.selectedOptions[0]), 0);
      if (saved < over) continue;
      if (!best || pick.length < best.pick.length || (pick.length === best.pick.length && saved < best.saved)) {
        best = {pick, saved};
      }
    }
    return best ? best.pick : [];
  }

  // D. 카테고리별 합계 (포함한 구독 기준)
  function updateCategories(included, monthly) {
    const sums = new Map();
    included.forEach(item => {
      const value = monthlyOf(item.select.selectedOptions[0]);
      if (value === null) return;
      sums.set(item.service.category, (sums.get(item.service.category) || 0) + value);
    });
    const rows = [...sums].sort((a, b) => b[1] - a[1]).map(([category, value]) => {
      const share = monthly > 0 ? Math.round(value / monthly * 100) : 0;
      const li = document.createElement('li');
      const label = document.createElement('span');
      label.textContent = category;
      const bar = document.createElement('span');
      bar.className = 'calc-category-bar';
      bar.setAttribute('aria-hidden', 'true');
      const fill = document.createElement('span');
      fill.style.width = share + '%';
      bar.append(fill);
      const amount = document.createElement('strong');
      amount.textContent = '월 ' + money.format(value) + '원 · ' + share + '%';
      li.append(label, bar, amount);
      return li;
    });
    byId('calc-category-list').replaceChildren(...rows);
  }

  function add(service) {
    if (selected.has(service.id)) return;
    const row = document.createElement('article');
    row.className = 'calc-selected-row';

    const identity = document.createElement('div');
    identity.className = 'calc-selected-identity';
    const name = document.createElement('strong');
    name.textContent = service.name;
    identity.append(service.card.querySelector('.calc-service-logo').cloneNode(true), name);

    const select = document.createElement('select');
    select.className = 'calc-selected-plan-select';
    select.setAttribute('aria-label', service.name + ' 요금제');
    select.append(...service.plans.map(option => option.cloneNode(true)));

    const price = document.createElement('strong');
    price.className = 'calc-selected-price';
    const updatePrice = () => {
      const {amount, currency, period} = select.selectedOptions[0].dataset;
      const unit = currency === 'KRW' ? '원' : ' ' + currency;
      price.textContent = new Intl.NumberFormat('ko-KR', {maximumFractionDigits: 2}).format(Number(amount))
        + unit + (period === 'YEARLY' ? ' /년' : ' /월');
      updateTotals();
    };
    select.addEventListener('change', updatePrice);

    // 빼 보기 스위치: 끄면 합계에서 빠지고 절약액이 보인다
    const toggleLabel = document.createElement('label');
    toggleLabel.className = 'calc-include';
    const toggle = document.createElement('input');
    toggle.type = 'checkbox';
    toggle.checked = true;
    toggle.setAttribute('aria-label', service.name + ' 합계에 포함');
    const toggleText = document.createElement('span');
    toggleText.textContent = '포함';
    toggle.addEventListener('change', () => {
      row.classList.toggle('excluded', !toggle.checked);
      toggleText.textContent = toggle.checked ? '포함' : '뺌';
      updateTotals();
    });
    toggleLabel.append(toggle, toggleText);

    const remove = document.createElement('button');
    remove.type = 'button';
    remove.className = 'calc-remove-plan';
    remove.setAttribute('aria-label', service.name + ' 제거');
    remove.textContent = '×';
    remove.addEventListener('click', () => {
      selected.delete(service.id);
      row.remove();
      service.button.disabled = false;
      service.button.textContent = '＋ 추가';
      updateTotals();
      (service.card.hidden ? search : service.button).focus();
    });

    row.append(identity, select, price, toggleLabel, remove);
    list.append(row);
    selected.set(service.id, {service, select, toggle, row});
    select.focus();
    service.button.disabled = true;
    service.button.textContent = '추가됨';
    updatePrice();
  }

  function showMatches() {
    const query = search.value.normalize('NFKC').toLocaleLowerCase().replace(/\s+/g, '');
    let found = false;
    services.forEach(service => {
      const name = service.name.normalize('NFKC').toLocaleLowerCase().replace(/\s+/g, '');
      const matches = query !== '' && name.includes(query);
      service.card.hidden = !matches;
      if (matches) found = true;
    });
    clear.hidden = !search.value;
    searchResults.hidden = !query;
    searchEmpty.hidden = found;
  }

  services.forEach(service => service.button.addEventListener('click', () => add(service)));
  search.addEventListener('input', showMatches);
  clear.addEventListener('click', () => {
    search.value = '';
    showMatches();
    search.focus();
  });
  budget.addEventListener('input', updateTotals);
  byId('calc-budget-fit-apply').addEventListener('click', () => {
    fitSuggestion.forEach(item => {
      item.toggle.checked = false;
      item.toggle.dispatchEvent(new Event('change'));
    });
  });
  run.addEventListener('click', () => {
    results.hidden = false;
    run.setAttribute('aria-expanded', 'true');
    byId('calc-results-title').focus({preventScroll: true});
    results.scrollIntoView({behavior: 'smooth', block: 'nearest'});
  });

  showMatches();
  updateTotals();
})();
