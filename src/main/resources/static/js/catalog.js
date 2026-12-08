(() => {
  const form = document.getElementById('catalog-search');
  const results = document.getElementById('catalog-results');
  const input = document.getElementById('catalog-q');
  if (!form || !results || !input) return;

  let timer;
  let controller;

  const syncCategories = category => {
    document.querySelectorAll('.category-link').forEach(link => {
      const slug = new URL(link.href).searchParams.get('category') || '';
      link.classList.toggle('selected', slug === category);
      if (slug === category) link.setAttribute('aria-current', 'true');
      else link.removeAttribute('aria-current');
    });
  };

  async function update(target, historyMode, record = false) {
    clearTimeout(timer);
    controller?.abort();
    const request = new AbortController();
    controller = request;
    const fragment = new URL('/services/cards', target);
    fragment.search = target.search;
    // Enter로 확정한 검색만 결과 0건 기록 대상 (주소창에는 넣지 않는다)
    if (record) fragment.searchParams.set('record', '1');
    results.setAttribute('aria-busy', 'true');
    try {
      const response = await fetch(fragment, {signal: request.signal});
      if (!response.ok) throw new Error('Catalog request failed');
      const html = await response.text();
      if (request.signal.aborted) return;
      results.innerHTML = html;
      form.elements.sort.value = target.searchParams.get('sort') || 'name';
      syncCategories(target.searchParams.get('category') || '');
      if (historyMode && target.href !== location.href) history[historyMode](null, '', target);
    } catch (error) {
      if (error.name !== 'AbortError') location.assign(target);
    } finally {
      if (controller === request) results.removeAttribute('aria-busy');
    }
  }

  // 사용자가 정렬 태그를 직접 고른 경우에만 정렬값을 보낸다. 고르지 않았으면 서버 기본값(검색어가 있으면 관련도순)을 쓴다
  let sortChosen = new URL(location.href).searchParams.has('sort');

  function searchTarget() {
    const target = new URL(form.action);
    const q = input.value.trim();
    if (q) target.searchParams.set('q', q);
    else {
      const category = new URL(location.href).searchParams.get('category');
      if (category) target.searchParams.set('category', category);
    }
    if (!q || sortChosen) target.searchParams.set('sort', form.elements.sort.value);
    return target;
  }

  input.addEventListener('input', () => {
    clearTimeout(timer);
    controller?.abort();
    timer = setTimeout(() => update(searchTarget(), 'replaceState'), 220);
  });
  form.addEventListener('submit', event => {
    event.preventDefault();
    update(searchTarget(), 'pushState', true);
  });

  document.querySelector('.catalog-shell').addEventListener('click', event => {
    const link = event.target.closest('.sort-tags a, .category-link');
    if (!link || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    const target = new URL(link.href);
    if (link.classList.contains('category-link')) {
      input.value = '';
      target.searchParams.set('sort', form.elements.sort.value);
    } else {
      sortChosen = true;
      const q = input.value.trim();
      if (q) {
        target.searchParams.set('q', q);
        target.searchParams.delete('category');
      }
    }
    update(target, 'pushState');
  });

  window.addEventListener('popstate', () => {
    const target = new URL(location.href);
    input.value = target.searchParams.get('q') || '';
    update(target);
  });

  syncCategories(new URL(location.href).searchParams.get('category') || '');
})();
