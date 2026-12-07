(() => {
  const root = document.querySelector('.guide-detail-page');
  if (!root) return;

  const routeButtons = [...root.querySelectorAll('.guide-route-choice')];
  const tabs = [...root.querySelectorAll('.guide-tab')];
  const modePanels = [...root.querySelectorAll('[data-mode-panel]')];
  let currentMode = 'cancel';
  let currentRoute = 'WEBSITE';

  const routeContent = {
    WEBSITE: {
      title: ' 웹사이트에서 구독 해지',
      cancel: ['공식 웹사이트에서 계정 또는 멤버십 메뉴를 확인해 주세요.'],
      refund: '결제 내역에서 구매처를 확인한 뒤 해당 서비스의 공식 환불 정책을 확인하세요.'
    },
    OTHER: {
      title: ' 앱에서 직접 구독 해지',
      cancel: ['서비스 앱의 내 정보 또는 구독 관리 메뉴를 확인해 주세요.'],
      refund: '앱 내 고객센터 또는 구매 내역에서 환불 접수 방법을 확인하세요.'
    },
    GOOGLE: {
      title: ' Google Play 결제 관리',
      cancel: ['Play 스토어에서 프로필을 누르고 결제 및 정기 결제로 이동해 구독을 확인하세요.'],
      refund: 'Google Play 주문 내역에서 구매 건을 선택해 환불 가능 여부를 확인하세요.',
      url: 'https://support.google.com/googleplay/answer/7018481?hl=ko',
      refundUrl: 'https://support.google.com/googleplay/answer/2479637?hl=ko'
    },
    APPLE: {
      title: ' Apple App Store 구독 관리',
      cancel: ['기기의 설정에서 Apple 계정을 열고 구독 메뉴에서 해당 서비스를 선택하세요.'],
      refund: 'Apple 문제 신고 페이지에서 구매 내역을 선택하고 환불을 요청하세요.',
      url: 'https://support.apple.com/ko-kr/118428',
      refundUrl: 'https://reportaproblem.apple.com/'
    },
    TOSS: {
      title: ' 토스 결제 내역 확인',
      cancel: ['토스 앱 결제 내역에서 정기 결제 또는 해당 서비스의 결제 상세를 확인하세요.'],
      refund: '토스 결제 내역에서 가맹점과 거래 정보를 확인하고, 환불은 가맹점의 공식 창구에 문의하세요.'
    },
    TELECOM: {
      title: ' 통신사 결제 관리',
      cancel: ['통신사 앱의 콘텐츠 이용료 또는 구독 서비스 관리에서 해당 결제를 확인하세요.'],
      refund: '통신사 결제 내역을 확인한 뒤 서비스 제공사 또는 통신사 고객센터에 문의하세요.'
    }
  };

  function selectRoute(route) {
    currentRoute = route;
    routeButtons.forEach(button => {
      const active = button.dataset.route === route;
      button.classList.toggle('active', active);
      button.setAttribute('aria-pressed', String(active));
    });
    root.querySelectorAll('[data-route-panel]').forEach(panel => {
      panel.hidden = panel.dataset.routePanel !== route;
    });
    root.querySelectorAll('[data-guide-report]').forEach(link => {
      const url = new URL(link.href);
      url.searchParams.set('mode', currentMode.toUpperCase());
      url.searchParams.set('route', route);
      link.href = url.href;
    });
    const info = routeContent[route];
    modePanels.forEach(panel => {
      const active = panel.dataset.modePanel === currentMode;
      panel.hidden = !active;
      panel.querySelectorAll('[data-route-panel="' + route + '"] [data-route-title]').forEach(node => {
        node.textContent = info.title;
      });
      const empty = panel.querySelector('[data-route-panel="' + route + '"] .guide-route-empty');
      if (empty && currentMode === 'cancel') {
        const text = empty.querySelector('[data-empty-copy]');
        if (text) text.textContent = info.cancel[0];
        const linkHost = empty.querySelector('[data-route-help-links]');
        const target = info.url;
        if (linkHost && target) {
          linkHost.innerHTML = '<a class="btn btn-secondary" target="_blank" rel="noopener noreferrer" href="' + target + '">공식 안내 페이지에서 확인 ↗</a>';
          linkHost.hidden = false;
        }
      }
      if (empty && currentMode === 'refund') {
        const text = empty.querySelector('[data-empty-copy]');
        if (text) text.textContent = info.refund;
        const linkHost = empty.querySelector('[data-route-help-links]');
        const target = info.refundUrl || info.url;
        if (linkHost && target) {
          linkHost.innerHTML = '<a class="btn btn-secondary" target="_blank" rel="noopener noreferrer" href="' + target + '">공식 안내 페이지에서 확인 ↗</a>';
          linkHost.hidden = false;
        } else if (linkHost) {
          linkHost.innerHTML = '<p>이 결제처의 공식 환불 링크는 아직 확인되지 않았어요. 결제 내역의 가맹점 고객센터를 확인해 주세요.</p>';
          linkHost.hidden = false;
        }
      }
      const official = panel.querySelector('[data-route-panel="' + route + '"] [data-default-official]');
      const officialUrl = currentMode === 'refund' ? (info.refundUrl || info.url) : info.url;
      if (official && officialUrl) { official.href = officialUrl; official.hidden = false; }
      if (official && !officialUrl) official.hidden = true;
      const serviceOfficial = panel.querySelector('[data-route-panel="' + route + '"] [data-service-official]');
      if (serviceOfficial) {
        const routeUrl = route === 'WEBSITE' ? serviceOfficial.dataset.websiteUrl : info.url;
        serviceOfficial.hidden = !routeUrl;
        if (routeUrl) serviceOfficial.href = routeUrl;
      }
    });
  }

  function selectMode(mode) {
    currentMode = mode;
    tabs.forEach(tab => {
      const active = tab.dataset.mode === mode;
      tab.classList.toggle('active', active);
      tab.setAttribute('aria-selected', String(active));
    });
    selectRoute(currentRoute);
  }

  routeButtons.forEach(button => button.addEventListener('click', () => selectRoute(button.dataset.route)));
  tabs.forEach(tab => tab.addEventListener('click', () => selectMode(tab.dataset.mode)));
  root.querySelectorAll('[data-switch-mode]').forEach(link => link.addEventListener('click', event => {
    event.preventDefault();
    selectMode(link.dataset.switchMode);
    root.querySelector('.guide-tabs').scrollIntoView({ behavior: 'smooth', block: 'start' });
  }));
  root.querySelectorAll('.guide-copy-link').forEach(button => button.addEventListener('click', async () => {
    const url = new URL(location.href);
    url.hash = currentMode + '-' + currentRoute.toLowerCase();
    try {
      await navigator.clipboard.writeText(url.href);
      button.textContent = '복사했어요';
      window.setTimeout(() => { button.textContent = '링크 복사'; }, 1800);
    } catch {
      window.prompt('이 링크를 복사해 주세요.', url.href);
    }
  }));

  selectMode('cancel');
})();
