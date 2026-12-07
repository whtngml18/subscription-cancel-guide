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
  const money = new Intl.NumberFormat('ko-KR', {maximumFractionDigits: 0});
  const selected = new Map();

  const services = [...searchResults.querySelectorAll('.calc-service-result')].map(card => ({
    card,
    button: card.querySelector('button'),
    id: card.dataset.serviceId,
    name: card.dataset.search,
    plans: [...card.querySelectorAll('template')].map(template => template.content.firstElementChild)
  }));

  function updateTotals() {
    const options = [...selected.values()].map(item => item.select.selectedOptions[0]);
    const costed = options.filter(option => option.dataset.monthly !== undefined && Number.isFinite(Number(option.dataset.monthly)));
    const monthly = costed.reduce((sum, option) => sum + Number(option.dataset.monthly), 0);
    const annual = monthly * 12;
    byId('selected-count').textContent = options.length + '개';
    byId('selected-empty').hidden = options.length > 0;
    byId('calc-month').textContent = money.format(monthly);
    byId('calc-total-caption').textContent = '선택한 구독 ' + options.length + '개 · 연간 요금은 월로 환산';
    byId('calc-warning').hidden = costed.length === options.length;
    byId('result-month').textContent = money.format(monthly) + '원';
    byId('result-year').textContent = money.format(annual) + '원';
    byId('result-day').textContent = money.format(annual / 365) + '원';
    run.disabled = !options.length;
    if (run.disabled) {
      results.hidden = true;
      run.setAttribute('aria-expanded', 'false');
    }

    const limit = Number(budget.value);
    const percent = limit > 0 ? monthly / limit * 100 : 0;
    const difference = limit - monthly;
    byId('budget-meter').style.width = Math.min(percent, 100) + '%';
    byId('budget-meter').classList.toggle('over-budget', limit > 0 && difference < 0);
    byId('budget-result').textContent = limit > 0 ? '예산의 ' + Math.round(percent) + '%' : '예산을 입력하면 사용 비율을 확인할 수 있어요.';
    byId('budget-remaining').textContent = limit > 0
      ? money.format(Math.abs(difference)) + (difference < 0 ? '원 초과' : '원 남음') : '';

    const saveable = costed.filter(option => Number(option.value) > 0 && option.dataset.currency === 'KRW' && Number(option.dataset.amount) > 0);
    const params = new URLSearchParams();
    saveable.forEach(option => params.append('planIds', option.value));
    // 저장 카드: 저장할 수 있는 요금제가 있을 때만 보이고, 로그인 전이면 로그인 뒤 이 주소로 돌아온다
    saveCard.hidden = saveable.length === 0;
    byId('calc-save-count').textContent = saveable.length;
    byId('calc-save-skipped').hidden = saveable.length === options.length;
    save.href = '/my/subscriptions/import?' + params;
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

    row.append(identity, select, price, remove);
    list.append(row);
    selected.set(service.id, {select});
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
  run.addEventListener('click', () => {
    results.hidden = false;
    run.setAttribute('aria-expanded', 'true');
    byId('calc-results-title').focus({preventScroll: true});
    results.scrollIntoView({behavior: 'smooth', block: 'nearest'});
  });

  showMatches();
  updateTotals();
})();
