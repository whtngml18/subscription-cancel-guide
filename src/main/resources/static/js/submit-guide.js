// 제보 화면 글쓰기 도움: "예시 넣어 보기" 틀 채우기와 남은 글자 수
(function () {
    var text = document.getElementById('rawText');
    var button = document.getElementById('fillTemplate');
    var count = document.getElementById('rawTextCount');
    if (!text) {
        return;
    }

    const template = "1. (어디쯤) '(버튼 이름)'을 눌러요.\n"
        + "2. (어디쯤) '(버튼 이름)'을 눌러요.\n"
        + "3. '(버튼 이름)'을 누르고 결과를 확인해요.";

    function updateCount() {
        if (count) {
            count.textContent = text.value.length + ' / ' + text.maxLength;
        }
    }

    if (button) {
        button.hidden = false;
        button.addEventListener('click', function () {
            // 이미 쓴 글을 지우지 않게 비어 있을 때만 채운다
            if (text.value.trim() === '') {
                text.value = template;
                text.dispatchEvent(new Event('input'));
            }
            text.focus();
        });
    }

    text.addEventListener('input', updateCount);
    updateCount();
})();

(function () {
    // 첨부한 캡처를 순서대로 작게 보여 주고, 한 장씩 뺄 수 있게 한다
    const form = document.getElementById('submissionForm');
    if (!form) return;

    const screenshots = document.getElementById('screenshots');
    const selectedList = document.getElementById('selectedScreenshots');
    if (!screenshots || !selectedList) return;
    let objectUrls = [];

    function removeFile(index) {
        const transfer = new DataTransfer();
        Array.from(screenshots.files).forEach((file, position) => {
            if (position !== index) transfer.items.add(file);
        });
        screenshots.files = transfer.files;
        screenshots.dispatchEvent(new Event('change', { bubbles: true }));
        const buttons = selectedList.querySelectorAll('button');
        (buttons[Math.min(index, buttons.length - 1)] || screenshots).focus();
    }

    function renderFiles() {
        objectUrls.forEach(url => URL.revokeObjectURL(url));
        objectUrls = [];
        selectedList.replaceChildren();
        const files = Array.from(screenshots.files);
        selectedList.hidden = files.length === 0;
        files.forEach((file, index) => {
            const row = document.createElement('li');
            const label = document.createElement('span');
            label.textContent = (index + 1) + '번';
            const image = document.createElement('img');
            const url = URL.createObjectURL(file);
            objectUrls.push(url);
            image.src = url;
            image.alt = '';
            const remove = document.createElement('button');
            remove.className = 'btn btn-secondary btn-sm';
            remove.type = 'button';
            remove.textContent = '빼기';
            remove.setAttribute('aria-label', (index + 1) + '번 캡처 빼기');
            remove.addEventListener('click', () => removeFile(index));
            row.append(label, image, remove);
            selectedList.append(row);
        });
    }

    try {
        screenshots.files = new DataTransfer().files;
        screenshots.addEventListener('change', renderFiles);
    } catch {
        // 브라우저가 FileList 편집을 지원하지 않으면 기본 파일 입력을 쓴다.
    }
})();
