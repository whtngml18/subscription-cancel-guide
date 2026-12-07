(() => {
    const planFields = [
        ['name', '상품 이름', 'text'], ['amount', '실제 결제 금액', 'number'],
        ['currency', '통화', 'text'], ['period', '결제 주기', 'period'],
        ['monthlyEquivalentKrw', '외화 상품의 원화 월 환산액', 'number'],
        ['sourceUrl', '공식 가격 출처', 'url'], ['verifiedAt', '최종 확인일', 'date'],
        ['benefits', '혜택', 'text'], ['active', '현재 판매 중', 'checkbox']
    ];
    const aliasFields = [['type', '유형', 'aliasType'], ['value', '이름 또는 사이트 주소', 'text']];
    function reindex(group) {
        document.querySelectorAll(`[data-row="${group}"]`).forEach((row, index) => {
            row.querySelectorAll('[name]').forEach(input => {
                input.name = input.name.replace(/\[\d+\]/, `[${index}]`);
            });
        });
    }
    function add(group, fields, max) {
        const target = document.getElementById(group === 'plans' ? 'plan-rows' : 'alias-rows');
        if (target.children.length >= max) { alert(`최대 ${max}개까지 등록할 수 있어요.`); return; }
        const row = document.createElement('fieldset');
        row.dataset.row = group;
        row.style.cssText = 'margin:20px 0;padding:20px;border:1px solid #ddd;border-radius:12px';
        const legend = document.createElement('legend');
        legend.textContent = group === 'plans' ? '요금제' : '검색 표기';
        row.append(legend);
        fields.forEach(([field, title, type]) => {
            const label = document.createElement('label');
            label.append(title + ' ');
            const select = ['period', 'aliasType'].includes(type);
            const input = document.createElement(select ? 'select' : 'input');
            input.name = `${group}[0].${field}`;
            if (select) {
                const options = type === 'period' ? [['MONTHLY', '월간'], ['YEARLY', '연간']]
                    : [['SERVICE_NAME', '서비스 이름'], ['MERCHANT', '가맹점명'], ['PAYMENT_PROVIDER', '결제대행사명'], ['DOMAIN', '사이트 주소']];
                options.forEach(([value, text]) => input.add(new Option(text, value)));
            } else {
                input.type = type;
                if (type === 'number') { input.min = '0'; input.step = field === 'amount' ? '0.01' : '0.0001'; }
                if (field === 'currency') { input.value = 'KRW'; input.maxLength = 3; }
                if (type === 'checkbox') { input.checked = true; input.value = 'true'; }
            }
            label.append(input);
            row.append(label);
            if (type === 'checkbox') {
                const marker = document.createElement('input');
                marker.type = 'hidden'; marker.name = `_${group}[0].${field}`; marker.value = 'on'; row.append(marker);
            }
        });
        const remove = document.createElement('button');
        remove.type = 'button'; remove.className = 'btn btn-secondary'; remove.dataset.remove = '';
        remove.textContent = '이 항목 제거';
        row.append(remove); target.append(row); reindex(group);
        row.querySelector('input,select')?.focus();
    }
    document.getElementById('add-plan').addEventListener('click', () => add('plans', planFields, 50));
    document.getElementById('add-alias').addEventListener('click', () => add('aliases', aliasFields, 100));
    document.addEventListener('click', event => {
        if (!event.target.matches('[data-remove]')) return;
        const row = event.target.closest('[data-row]'); const group = row.dataset.row;
        row.remove(); reindex(group);
    });
})();
