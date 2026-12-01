// 서비스 찾기: 입력·정렬·카테고리를 바꾸면 화면을 새로 열지 않고 결과 부분(/services/cards)만 바꾼다.
// 주소창의 ?q=&category=&sort= 도 같이 바꿔서 새로고침·뒤로가기·링크 공유가 같은 결과를 보여준다.
// 자바스크립트가 없으면 이 파일 없이 폼(GET)과 링크로 똑같이 동작한다.
(() => {
    const form = document.getElementById('catalog-form');
    const results = () => document.getElementById('catalog-results');
    const status = document.getElementById('catalog-status');
    const rail = document.querySelector('.catalog-rail');
    if (!form || !results() || !status || !rail) return;

    const input = form.elements.q;
    const categoryInput = form.elements.category;
    const sortSelect = document.querySelector('select[name="sort"]');
    let latest = 0;           // 가장 최근 요청 번호. 늦게 도착한 예전 응답은 버린다
    let controller = null;    // 이전 요청 취소용
    let timer = null;

    function params() {
        const p = new URLSearchParams();
        const q = input.value.trim();
        if (q) p.set('q', q);
        else if (categoryInput.value) p.set('category', categoryInput.value);
        if (sortSelect.value !== 'name') p.set('sort', sortSelect.value);
        return p;
    }

    // 왼쪽 메뉴의 "지금 보는 카테고리" 표시와 링크의 정렬값을 맞춘다
    function syncRail() {
        const searching = input.value.trim() !== '';
        rail.querySelectorAll('a[data-category]').forEach((link) => {
            const slug = link.dataset.category;
            const p = new URLSearchParams();
            if (slug) p.set('category', slug);
            if (sortSelect.value !== 'name') p.set('sort', sortSelect.value);
            link.href = '/services' + (p.toString() ? '?' + p : '');
            if (!searching && slug === categoryInput.value) link.setAttribute('aria-current', 'page');
            else link.removeAttribute('aria-current');
        });
    }

    async function load(push) {
        const p = params();
        const query = p.toString() ? '?' + p : '';
        if (push === 'push') history.pushState(null, '', '/services' + query);
        else if (push === 'replace') history.replaceState(null, '', '/services' + query);
        syncRail();

        const number = ++latest;
        if (controller) controller.abort();
        controller = new AbortController();
        results().setAttribute('aria-busy', 'true');
        status.hidden = false;
        status.textContent = '불러오는 중…';
        try {
            const response = await fetch('/services/cards' + query, {
                headers: { Accept: 'text/html' },
                signal: controller.signal
            });
            if (!response.ok) throw new Error(String(response.status));
            const html = await response.text();
            if (number !== latest) return;
            results().outerHTML = html;
            status.hidden = true;
            status.textContent = '';
        } catch (error) {
            if (error.name === 'AbortError' || number !== latest) return;
            results().removeAttribute('aria-busy');
            status.textContent = '결과를 불러오지 못했어요.';
            const retry = document.createElement('button');
            retry.type = 'button';
            retry.textContent = '다시 시도';
            retry.addEventListener('click', () => load(null));
            status.append(retry);
        }
    }

    input.addEventListener('input', () => {
        clearTimeout(timer);
        timer = setTimeout(() => load('replace'), 250);
    });
    form.addEventListener('submit', (event) => {
        event.preventDefault();
        clearTimeout(timer);
        load('push');
    });
    sortSelect.addEventListener('change', () => load('push'));
    rail.addEventListener('click', (event) => {
        const link = event.target.closest('a[data-category]');
        if (!link || event.metaKey || event.ctrlKey || event.shiftKey || event.button !== 0) return;
        event.preventDefault();
        // 카테고리를 고르면 검색어를 지우고 그 카테고리 목록을 보여준다
        input.value = '';
        categoryInput.value = link.dataset.category;
        load('push');
    });
    // 뒤로가기·앞으로가기: 주소창 값으로 입력 칸을 되돌리고 결과를 다시 불러온다
    window.addEventListener('popstate', () => {
        const p = new URLSearchParams(location.search);
        input.value = p.get('q') || '';
        categoryInput.value = p.get('category') || '';
        sortSelect.value = p.get('sort') || 'name';
        if (!sortSelect.value) sortSelect.value = 'name';
        clearTimeout(timer);
        load(null);
    });
})();
