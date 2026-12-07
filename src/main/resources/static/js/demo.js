(() => {
  const list = document.querySelector('#demo-sub-list');
  const monthly = document.querySelector('#demo-monthly');
  const annual = document.querySelector('#demo-annual');
  const count = document.querySelector('#demo-sub-count');
  const money = value => `${new Intl.NumberFormat('ko-KR').format(value)}원`;

  const updateTotal = () => {
    const total = [...list.querySelectorAll('.demo-sub')].reduce((sum, row) => sum + Number(row.dataset.price), 0);
    monthly.textContent = money(total);
    annual.textContent = money(total * 12);
    count.textContent = String(list.querySelectorAll('.demo-sub').length);
  };

  list.addEventListener('click', event => {
    const button = event.target.closest('.demo-remove');
    if (!button) return;
    button.closest('.demo-sub').remove();
    updateTotal();
  });

  document.querySelector('#demo-add-button').addEventListener('click', () => {
    const select = document.querySelector('#demo-add-select');
    const option = select.selectedOptions[0];
    if (!option.value) return;
    const name = option.dataset.name;
    const price = Number(option.value);
    if ([...list.querySelectorAll('.demo-sub-name strong')].some(item => item.textContent === name)) return;
    const row = document.createElement('div');
    row.className = 'demo-sub';
    row.dataset.price = String(price);
    row.innerHTML = `<span class="demo-logo logo-extra">${name.slice(0,1)}</span><span class="demo-sub-name"><strong></strong><small>대표 요금제 · 매월 1일</small></span><strong class="demo-price"></strong><button class="demo-remove" type="button" aria-label="${name} 예시 삭제">×</button>`;
    row.querySelector('.demo-sub-name strong').textContent = name;
    row.querySelector('.demo-price').textContent = money(price);
    list.append(row);
    select.value = '';
    updateTotal();
  });

  const copy = {
    '앱 알림': ['앱', '앱 알림 예시', '넷플릭스 결제가 2일 뒤 예정되어 있어요.'],
    '이메일': ['메일', '이메일 예시', '받은 편지함에 결제 알림이 도착한 모습이에요. 실제 메일은 보내지 않았어요.'],
    '카카오톡': ['톡', '카카오톡 알림 예시', '구독 안내도 채널에서 알림을 받는 화면 예시예요. 실제 카카오톡은 보내지 않았어요.']
  };
  document.querySelectorAll('.channel-option').forEach(button => button.addEventListener('click', () => {
    document.querySelectorAll('.channel-option').forEach(item => item.classList.toggle('selected', item === button));
    const [icon, title, text] = copy[button.dataset.channel];
    document.querySelector('#channel-preview').innerHTML = `<span class="channel-icon">${icon}</span><p><strong>${title}</strong><br>${text}</p>`;
  }));

  const advice = {
    netflix: ['현재 요금 유지 검토', '사용자 4명이 함께 이용하고 있어요', '현재 프리미엄 요금제의 동시 시청 혜택을 자주 쓰는 예시입니다. 낮은 요금제로 바꾸기 전에 함께 이용하는 사람과 화질 제한을 확인해 보세요.'],
    melon: ['이용 패턴 확인', '월 6일 음악을 들은 예시예요', '더 낮은 요금제가 있는지 확인하기 전에 다운로드·오프라인 재생 혜택을 얼마나 쓰는지 비교해 보세요.'],
    google: ['저장 공간 확인', '저장 공간의 82%를 사용 중이에요', '현재 용량을 거의 채운 예시입니다. 요금제를 낮추면 저장 공간 초과 파일을 정리해야 할 수 있어요.']
  };
  document.querySelector('#advice-service').addEventListener('change', event => {
    const [status, title, body] = advice[event.target.value];
    const result = document.querySelector('#advice-result');
    result.querySelector('.advice-status').textContent = status;
    result.querySelector('h3').textContent = title;
    result.querySelector('p').textContent = body;
  });

  document.querySelector('#demo-email-toggle').addEventListener('change', event => {
    document.querySelector('#demo-consent-hint').textContent = event.target.checked
      ? '수신 동의와 이메일 주소를 함께 설정해야 알림을 받을 수 있는 예시입니다.'
      : '알림을 선택하지 않고 계속할 수 있습니다.';
  });
})();
