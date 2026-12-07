(() => {
  const main = document.querySelector('.my-dashboard-wrap');
  const dialog = document.querySelector('#register-dialog');
  const registerPlan = dialog.querySelector('#planId');
  const search = document.querySelector('#dashboard-search');
  const matches = document.querySelector('#dashboard-search-results');
  const rows = [...document.querySelectorAll('.dashboard-subscription-row')];
  const stateButtons = [...document.querySelectorAll('[data-list-state]')];
  const sortSelect = document.querySelector('#subscription-sort');
  const list = document.querySelector('#dashboard-subscription-list');
  const empty = document.querySelector('.dashboard-filter-empty');
  const count = document.querySelector('#dashboard-list-count');
  const budget = document.querySelector('#dashboard-budget');
  const monthly = Number(main.dataset.monthlyTotal);
  const money = new Intl.NumberFormat('ko-KR', {maximumFractionDigits: 0});
  let selectedState = 'active';

  document.querySelector('[data-open-register]').addEventListener('click', () => {
    registerPlan.value = '';
    dialog.showModal();
  });
  document.querySelector('[data-close-register]').addEventListener('click', () => dialog.close());
  dialog.addEventListener('click', event => { if (event.target === dialog) dialog.close(); });
  if (dialog.dataset.formError === 'true') dialog.showModal();

  const normalize = value => value.normalize('NFKC').toLowerCase().replace(/\s+/g, '');
  search.addEventListener('input', () => {
    matches.replaceChildren();
    const query = normalize(search.value);
    matches.hidden = !query;
    if (!query) return;

    const options = [...registerPlan.options].filter(option => option.value && normalize(option.textContent).includes(query)).slice(0, 8);
    for (const option of options) {
      const result = document.createElement('button');
      result.type = 'button';
      result.textContent = option.textContent;
      result.addEventListener('click', () => {
        registerPlan.value = option.value;
        dialog.showModal();
      });
      matches.append(result);
    }
    const direct = document.createElement('button');
    direct.type = 'button';
    direct.textContent = options.length ? '직접 등록하기' : '일치하는 요금제가 없어요 · 직접 등록하기';
    direct.addEventListener('click', () => {
      registerPlan.value = '';
      dialog.querySelector('#serviceName').value = search.value.trim().slice(0, 100);
      dialog.showModal();
    });
    matches.append(direct);
  });

  function renderRows() {
    const sort = sortSelect.value;
    const visible = rows.filter(row => row.dataset.state === selectedState);
    visible.sort((a, b) => {
      if (sort === 'amount') return Number(b.dataset.amount) - Number(a.dataset.amount);
      if (sort === 'name') return a.dataset.name.localeCompare(b.dataset.name, 'ko');
      return a.dataset.date.localeCompare(b.dataset.date);
    });

    rows.forEach(row => { row.hidden = row.dataset.state !== selectedState; });
    visible.forEach(row => list.append(row));
    empty.hidden = visible.length > 0;
    count.textContent = visible.length + '개';
  }

  stateButtons.forEach(button => button.addEventListener('click', () => {
    selectedState = button.dataset.listState;
    stateButtons.forEach(item => {
      item.classList.toggle('active', item === button);
      item.setAttribute('aria-pressed', String(item === button));
    });
    renderRows();
  }));
  sortSelect.addEventListener('change', renderRows);
  renderRows();

  document.querySelectorAll('select[data-edit-url]').forEach(select => select.addEventListener('change', () => {
    if (!select.value) return;
    const url = new URL(select.dataset.editUrl, location.href);
    url.searchParams.set('plan', select.value);
    location.assign(url);
  }));

  document.querySelectorAll('[data-confirm-delete]').forEach(form => form.addEventListener('submit', event => {
    if (!window.confirm('이 구독과 저장한 사용량 기록을 삭제할까요?')) event.preventDefault();
  }));

  const comparisons = [...document.querySelectorAll('.recommendation-compare')];
  function updateComparison(section) {
    const option = section.querySelector('.compare-plan').selectedOptions[0];
    section.hidden = !option;
    if (!option) return;

    const alternative = Number(option.dataset.monthly);
    const projected = monthly - Number(section.dataset.currentMonthly) + alternative;
    const limit = Number(budget.value);
    section.querySelector('[data-comparison-price]').textContent = option.textContent + ' · 월 ' + money.format(alternative) + '원';
    section.querySelector('[data-comparison-benefits]').textContent = option.dataset.benefits;
    const budgetImpact = limit > 0
      ? ' · 예산 ' + money.format(Math.abs(limit - projected)) + (limit < projected ? '원 초과' : '원 남음')
      : '';
    section.querySelector('[data-comparison-total]').textContent = '변경 시 월 합계 ' + money.format(projected) + '원' + budgetImpact;
  }

  function renderBudget() {
    const limit = Number(budget.value);
    const ratio = limit > 0 ? monthly / limit * 100 : 0;
    const balance = limit - monthly;
    const meter = document.querySelector('#dashboard-budget-meter');
    meter.style.width = Math.min(ratio, 100) + '%';
    meter.classList.toggle('over-budget', limit > 0 && balance < 0);
    document.querySelector('#dashboard-budget-ratio').textContent = limit > 0 ? '예산의 ' + Math.round(ratio) + '%' : '선택 입력';
    document.querySelector('#dashboard-budget-balance').textContent = limit > 0
      ? money.format(Math.abs(balance)) + (balance < 0 ? '원 초과' : '원 남음') : '';
    comparisons.forEach(updateComparison);
  }

  try { budget.value = localStorage.getItem(main.dataset.budgetKey) || ''; } catch {}
  budget.addEventListener('input', () => {
    try { localStorage.setItem(main.dataset.budgetKey, budget.value); } catch {}
    renderBudget();
  });
  comparisons.forEach(section => section.querySelector('select').addEventListener('change', () => updateComparison(section)));
  renderBudget();

  document.querySelector('#plan-analysis-result')?.scrollIntoView({block: 'start'});
})();
