// 관리자 "가리기 고치기": 그림 위를 끌어서 가릴 네모를 그리면 그림 실제 픽셀 좌표로 바꿔 보낸다.
// 마우스와 터치를 함께 다루려고 pointer 이벤트를 쓴다.
(function () {
    'use strict';

    var canvas = document.querySelector('[data-mask-canvas]');
    var form = document.querySelector('[data-mask-form]');
    if (!canvas || !form) return;
    var image = canvas.querySelector('img');
    var draft = canvas.querySelector('[data-mask-draft]');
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

    canvas.addEventListener('pointerdown', function (event) {
        if (event.button !== 0) return;
        event.preventDefault();
        start = point(event);
        canvas.setPointerCapture(event.pointerId);
        draft.hidden = false;
        draft.style.left = start.x + 'px';
        draft.style.top = start.y + 'px';
        draft.style.width = '0px';
        draft.style.height = '0px';
    });

    canvas.addEventListener('pointermove', function (event) {
        if (!start) return;
        var box = area(start, point(event));
        draft.style.left = box.left + 'px';
        draft.style.top = box.top + 'px';
        draft.style.width = box.width + 'px';
        draft.style.height = box.height + 'px';
    });

    canvas.addEventListener('pointerup', function (event) {
        if (!start) return;
        var end = point(event);
        var box = area(start, end);
        start = null;
        draft.hidden = true;
        // 화면 크기 → 그림 실제 픽셀
        var scaleX = image.naturalWidth / end.width;
        var scaleY = image.naturalHeight / end.height;
        var x = Math.floor(box.left * scaleX);
        var y = Math.floor(box.top * scaleY);
        var width = Math.min(Math.ceil(box.width * scaleX), image.naturalWidth - x);
        var height = Math.min(Math.ceil(box.height * scaleY), image.naturalHeight - y);
        if (width < MIN_SIZE || height < MIN_SIZE) return;
        form.elements.x.value = x;
        form.elements.y.value = y;
        form.elements.width.value = width;
        form.elements.height.value = height;
        form.submit();
    });

    canvas.addEventListener('pointercancel', function () {
        start = null;
        draft.hidden = true;
    });
})();
