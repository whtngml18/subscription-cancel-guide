// "캡처로 보여 주기": 가린 캡처 위를 끌어서 누를 곳을 그리면 그림 실제 픽셀 좌표로 바꿔 폼에 채운다.
// 개인정보 확인 체크와 함께 저장해야 하므로 손을 떼도 바로 보내지 않고, 그린 네모를 남겨 둔다.
(function () {
    'use strict';

    var canvas = document.querySelector('[data-target-canvas]');
    var form = document.querySelector('[data-target-form]');
    if (!canvas || !form) return;
    var image = canvas.querySelector('img');
    var draft = canvas.querySelector('[data-target-draft]');
    var MIN_SIZE = 8;
    var start = null;

    function point(event) {
        var rect = image.getBoundingClientRect();
        return {
            x: Math.min(Math.max(event.clientX - rect.left, 0), rect.width),
            y: Math.min(Math.max(event.clientY - rect.top, 0), rect.height),
            width: rect.width,
            height: rect.height
        };
    }

    function area(a, b) {
        return {
            left: Math.min(a.x, b.x),
            top: Math.min(a.y, b.y),
            width: Math.abs(a.x - b.x),
            height: Math.abs(a.y - b.y)
        };
    }

    function show(box) {
        draft.hidden = false;
        draft.style.left = box.left + 'px';
        draft.style.top = box.top + 'px';
        draft.style.width = box.width + 'px';
        draft.style.height = box.height + 'px';
    }

    canvas.addEventListener('pointerdown', function (event) {
        if (event.button !== 0) return;
        event.preventDefault();
        start = point(event);
        canvas.setPointerCapture(event.pointerId);
        show({ left: start.x, top: start.y, width: 0, height: 0 });
    });

    canvas.addEventListener('pointermove', function (event) {
        if (start) show(area(start, point(event)));
    });

    canvas.addEventListener('pointerup', function (event) {
        if (!start) return;
        var end = point(event);
        var box = area(start, end);
        start = null;
        var scaleX = image.naturalWidth / end.width;
        var scaleY = image.naturalHeight / end.height;
        var x = Math.floor(box.left * scaleX);
        var y = Math.floor(box.top * scaleY);
        var width = Math.min(Math.ceil(box.width * scaleX), image.naturalWidth - x);
        var height = Math.min(Math.ceil(box.height * scaleY), image.naturalHeight - y);
        if (width < MIN_SIZE || height < MIN_SIZE) {
            draft.hidden = true;
            return;
        }
        form.elements.x.value = x;
        form.elements.y.value = y;
        form.elements.width.value = width;
        form.elements.height.value = height;
    });

    canvas.addEventListener('pointercancel', function () {
        start = null;
        draft.hidden = true;
    });
})();
