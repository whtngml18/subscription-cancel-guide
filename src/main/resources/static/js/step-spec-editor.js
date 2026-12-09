// 관리자 단계 그림 편집기 (그림 3c). 입력 칸과 JSON 칸(screenSpecJson)을 서로 맞추고,
// 바뀔 때마다 서버 미리보기(실제 안내와 같은 그림 조각)를 불러온다. JavaScript가 없으면 JSON 칸만으로 고친다.
(function () {
    var editor = document.getElementById('specEditor');
    if (!editor) return;

    var form = editor.closest('form');
    var json = document.getElementById('screenSpecJson');
    var modeBox = editor.querySelector('[data-spec-mode]');
    var fieldsBox = editor.querySelector('[data-spec-fields]');
    var partsList = editor.querySelector('[data-spec-parts]');
    var partTemplate = editor.querySelector('[data-spec-part-template]');
    var addPartButton = editor.querySelector('[data-spec-add-part]');
    var phonePreview = document.querySelector('[data-phone-preview]');
    var specPreview = document.querySelector('[data-spec-preview]');
    var MAX_PARTS = 12;
    var savedSpecJson = '';
    var timer = null;
    var partSeq = 0;

    function one(name) { return editor.querySelector('[data-spec="' + name + '"]'); }
    function all(name) { return Array.prototype.slice.call(editor.querySelectorAll('[data-spec="' + name + '"]')); }
    function targetRadio(value) { return editor.querySelector('input[name="specTarget"][value="' + value + '"]'); }
    function activeTabRadio(index) { return editor.querySelector('input[name="specActiveTab"][value="' + index + '"]'); }
    function text(input) { return input.value.trim(); }
    function stepValue(id) { var field = document.getElementById(id); return field ? field.value : ''; }

    function post(url, data) {
        var body = new URLSearchParams(data);
        var csrf = form.querySelector('input[name="_csrf"]');
        if (csrf) body.append('_csrf', csrf.value);
        return fetch(url, { method: 'POST', body: body, credentials: 'same-origin' }).then(function (response) {
            if (!response.ok) throw new Error(response.status);
            return response.text();
        });
    }

    // ---------- 부품 줄 ----------

    function addPartRow(part) {
        var row = partTemplate.content.firstElementChild.cloneNode(true);
        row.querySelector('[data-part="kind"]').value = part.kind || 'ROW';
        row.querySelector('[data-part="label"]').value = part.label || '';
        row.querySelector('[data-part="cell"]').value = part.cell || 'r2c1';
        var radio = row.querySelector('[data-part="target"]');
        radio.value = 'part-' + (partSeq++);
        radio.checked = part.target === true;
        row.querySelector('[data-part="remove"]').addEventListener('click', function () {
            row.remove();
            updateAddButton();
            changed();
        });
        partsList.appendChild(row);
        updateAddButton();
        return row;
    }

    function updateAddButton() {
        addPartButton.disabled = partsList.children.length >= MAX_PARTS;
    }

    // ---------- 명세 → 입력 칸 ----------

    function fill(spec) {
        var header = spec.header || {};
        var actions = header.actions || [];
        var tabBar = spec.tabBar || {};
        var items = tabBar.items || [];
        var dialog = spec.dialog || {};
        var buttons = dialog.buttons || [];

        one('frame').value = spec.frame || 'PHONE_ANDROID';
        one('screenType').value = spec.screenType || 'LIST';
        one('title').value = header.title || '';
        one('back').checked = header.back === true;
        editor.querySelectorAll('input[name="specTarget"], input[name="specActiveTab"]').forEach(function (radio) {
            radio.checked = false;
        });

        all('action').forEach(function (input, i) {
            var action = actions[i];
            input.value = action && action.label ? action.label : '';
            if (action && action.target === true) targetRadio('action-' + i).checked = true;
        });

        partsList.textContent = '';
        (spec.parts || []).slice(0, MAX_PARTS).forEach(addPartRow);
        updateAddButton();

        all('tab').forEach(function (input, i) {
            var item = items[i];
            input.value = item || '';
            if (item && item === tabBar.active) activeTabRadio(i).checked = true;
            if (item && item === tabBar.target) targetRadio('tab-' + i).checked = true;
        });

        one('dialogTitle').value = dialog.title || '';
        one('dialogMessage').value = dialog.message || '';
        all('dialogButton').forEach(function (input, i) {
            var button = buttons[i];
            input.value = button || '';
            if (button && button === dialog.target) targetRadio('dialog-' + i).checked = true;
        });
    }

    // ---------- 입력 칸 → 명세 ----------

    function collect() {
        var checked = editor.querySelector('input[name="specTarget"]:checked');
        var target = checked ? checked.value : '';

        var actions = [];
        all('action').forEach(function (input, i) {
            if (text(input)) actions.push({ label: text(input), target: target === 'action-' + i });
        });

        var parts = [];
        Array.prototype.forEach.call(partsList.children, function (row) {
            var label = text(row.querySelector('[data-part="label"]'));
            if (!label) return;
            parts.push({
                kind: row.querySelector('[data-part="kind"]').value,
                label: label,
                cell: row.querySelector('[data-part="cell"]').value,
                target: row.querySelector('[data-part="target"]').checked
            });
        });

        var spec = {
            frame: one('frame').value,
            screenType: one('screenType').value,
            header: { title: text(one('title')), back: one('back').checked, actions: actions },
            parts: parts
        };

        var items = [];
        var tabBar = { items: items };
        all('tab').forEach(function (input, i) {
            var item = text(input);
            if (!item) return;
            items.push(item);
            if (activeTabRadio(i).checked) tabBar.active = item;
            if (target === 'tab-' + i) tabBar.target = item;
        });
        if (items.length) spec.tabBar = tabBar;

        var buttons = [];
        var dialog = { buttons: buttons };
        all('dialogButton').forEach(function (input, i) {
            var button = text(input);
            if (!button) return;
            buttons.push(button);
            if (target === 'dialog-' + i) dialog.target = button;
        });
        if (text(one('dialogTitle'))) dialog.title = text(one('dialogTitle'));
        if (text(one('dialogMessage'))) dialog.message = text(one('dialogMessage'));
        if (buttons.length || dialog.title || dialog.message) spec.dialog = dialog;

        return spec;
    }

    // ---------- 미리보기 ----------

    function schedulePreview() {
        clearTimeout(timer);
        timer = setTimeout(preview, 300);
    }

    function preview() {
        if (specPreview.hidden) return;
        post(specPreview.dataset.previewUrl, { screenSpecJson: json.value, targetLabel: stepValue('targetLabel') })
            .then(function (html) { specPreview.innerHTML = html; })
            .catch(function () { specPreview.textContent = '미리보기를 불러오지 못했어요. 저장할 때 다시 검사해요.'; });
    }

    function changed() {
        json.value = JSON.stringify(collect());
        schedulePreview();
    }

    // ---------- 예전 그림 / 화면 명세 그림 ----------

    function show(mode) {
        modeBox.querySelector('input[value="' + mode + '"]').checked = true;
        fieldsBox.hidden = mode !== 'spec';
        phonePreview.hidden = mode === 'spec';
        specPreview.hidden = mode !== 'spec';
    }

    // 단계 값(화면 이름·누를 버튼·위치·다른 메뉴)으로 만든 기본 그림을 서버에서 받아 채운다
    function fillFromStep() {
        return post(specPreview.dataset.defaultUrl, {
            screenName: stepValue('screenName'),
            targetLabel: stepValue('targetLabel'),
            position: stepValue('position'),
            otherMenus: stepValue('otherMenus')
        }).then(function (specJson) {
            json.value = specJson;
            fill(JSON.parse(specJson));
            preview();
        });
    }

    function useSpec() {
        show('spec');
        if (savedSpecJson) {
            json.value = savedSpecJson;
            fillFromJson();
            preview();
        } else {
            fillFromStep().catch(function () {
                specPreview.textContent = '기본 그림을 불러오지 못했어요. JSON 칸에 직접 써 주세요.';
            });
        }
    }

    function usePhone() {
        savedSpecJson = json.value;
        json.value = '';
        show('phone');
    }

    function fillFromJson() {
        try {
            var spec = JSON.parse(json.value);
            if (spec && typeof spec === 'object') fill(spec);
        } catch (e) {
            // 쓰는 중인 JSON은 틀릴 수 있다. 미리보기가 서버 검사 이유를 보여 준다
        }
    }

    // ---------- 연결 ----------

    modeBox.addEventListener('change', function (event) {
        if (event.target.value === 'spec') useSpec();
        else usePhone();
    });
    fieldsBox.addEventListener('input', changed);
    fieldsBox.addEventListener('change', changed);
    addPartButton.addEventListener('click', function () {
        addPartRow({ kind: 'ROW', cell: 'r2c1' }).querySelector('[data-part="label"]').focus();
    });
    editor.querySelector('[data-spec-reset]').addEventListener('click', function () {
        fillFromStep().catch(function () { specPreview.textContent = '기본 그림을 불러오지 못했어요.'; });
    });
    json.addEventListener('input', function () {
        if (!json.value.trim()) {
            show('phone');
            return;
        }
        show('spec');
        fillFromJson();
        schedulePreview();
    });
    // 모음에서 불러오기: 서버가 누를 곳을 단계 버튼으로 옮긴 명세를 돌려준다
    var loader = editor.querySelector('[data-spec-load]');
    if (loader) {
        loader.addEventListener('change', function () {
            if (!loader.value) return;
            post(loader.value, { targetLabel: stepValue('targetLabel') }).then(function (specJson) {
                json.value = specJson;
                fill(JSON.parse(specJson));
                preview();
            }).catch(function () {
                specPreview.textContent = '모음 그림을 불러오지 못했어요.';
            }).then(function () {
                loader.value = '';
            });
        });
    }

    var targetLabel = document.getElementById('targetLabel');
    if (targetLabel) targetLabel.addEventListener('input', schedulePreview);

    modeBox.hidden = false;
    if (json.value.trim()) {
        show('spec');
        fillFromJson();
        if (!specPreview.querySelector('.screen-spec')) preview();
    } else {
        show('phone');
    }
})();
