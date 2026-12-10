(function () {
    'use strict';

    const REPO = 'Damianjiang/TCraft-Launcher';
    const API_LATEST = 'https://api.github.com/repos/' + REPO + '/releases/latest';
    const API_RELEASES = 'https://api.github.com/repos/' + REPO + '/releases?per_page=30';
    const RELEASES = 'https://github.com/' + REPO + '/releases';
    const SITE = 'https://damianjiang.github.io/TCraft-Launcher/';
    const ANDROID_TAG = /-android$/i;
    const RETIRED = /\.(command|zip)$/i;

    const NODES = [
        { name: 'gh-proxy.com', base: 'https://gh-proxy.com/' },
        { name: 'gh-proxy.org', base: 'https://gh-proxy.org/' },
        { name: 'ghfast.top', base: 'https://ghfast.top/' },
        { name: 'ghproxy.net', base: 'https://ghproxy.net/' },
        { name: 'ghproxy.imciel.com', base: 'https://ghproxy.imciel.com/' },
        { name: 'GitHub 直连', base: '' }
    ];

    const modal = document.getElementById('dlModal');
    if (!modal) return;

    const sheet = modal.querySelector('.dl-sheet');
    let closing = false;
    let openingTimer = 0;

    const pcTab = document.getElementById('dlPc');
    const androidTab = document.getElementById('dlAndroid');
    const seg = pcTab ? pcTab.closest('.dl-seg') : null;
    const panel = modal.querySelector('.dl-panel');
    const nodeSelect = document.getElementById('dlNode');
    const testBtn = document.getElementById('dlTest');
    const title = document.getElementById('dlTitle');
    const meta = document.getElementById('dlMeta');
    const notes = document.getElementById('dlNotes');
    const log = document.getElementById('dlLog');
    const assetsBox = document.getElementById('dlAssets');
    const copyBtn = document.getElementById('dlCopy');
    const closeBtn = document.getElementById('dlClose');

    let channel = 'pc';
    let release = null;
    let releaseChannel = null;
    let assetBase = '';
    let requestId = 0;
    let segPlaced = false;
    let switching = false;
    let notesAnim = null;
    const cache = new Map();

    function detectDevice() {
        const ua = navigator.userAgent || '';
        if (/Android/i.test(ua) && !/Windows Phone/i.test(ua)) return 'android';
        if (/iPhone|iPad|iPod/i.test(ua)) return 'ios';
        if (/Macintosh/i.test(ua) && navigator.maxTouchPoints > 1) return 'ios';
        return 'pc';
    }

    function channelName(ch) {
        return ch === 'android' ? '安卓版' : '电脑版';
    }

    function setLog(text) {
        log.classList.add('plain');
        log.textContent = text;
    }

    function setMarkdown(text) {
        if (typeof window.renderMarkdown === 'function') {
            log.classList.remove('plain');
            log.innerHTML = window.renderMarkdown(text);
        } else {
            setLog(text);
        }
    }

    function withTimeout(url, ms) {
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), ms);
        return fetch(url, { signal: controller.signal, cache: 'no-store' })
            .finally(() => clearTimeout(timer));
    }

    function latestAndroid(list) {
        const items = (Array.isArray(list) ? list : [])
            .filter(item => item && item.tag_name && ANDROID_TAG.test(item.tag_name));
        items.sort((a, b) => String(b.published_at || '').localeCompare(String(a.published_at || '')));
        return items[0] || null;
    }

    async function loadChannel(node, ch) {
        const key = ch + '|' + node.name;
        if (cache.has(key)) return cache.get(key);

        const api = ch === 'android' ? API_RELEASES : API_LATEST;
        const urls = [];
        if (node.base) urls.push({ url: node.base + api, base: node.base });
        urls.push({ url: api, base: '' });

        let lastError = null;
        for (const item of urls) {
            try {
                const response = await withTimeout(item.url, 12000);
                if (!response.ok) throw new Error('HTTP ' + response.status);
                const data = await response.json();
                const found = ch === 'android' ? latestAndroid(data) : data;
                if (!found || !found.tag_name) {
                    throw new Error(ch === 'android' ? '暂未找到安卓版发布' : '返回内容不完整');
                }
                const result = { data: found, base: item.base };
                cache.set(key, result);
                return result;
            } catch (error) {
                lastError = error;
            }
        }
        throw lastError || new Error('获取版本信息失败');
    }

    function platformOf(name) {
        if (/\.apk$/i.test(name)) return 'Android';
        if (/\.exe$/i.test(name)) return 'Windows';
        if (/\.sh$/i.test(name)) return 'Linux';
        if (/\.dmg$/i.test(name)) return 'macOS';
        if (/\.jar$/i.test(name)) return '通用';
        if (/\.deb$/i.test(name)) return 'Debian';
        return '其他';
    }

    const OS_ORDER = {
        Windows: 0,
        macOS: 1,
        Linux: 2,
        Debian: 3,
        '通用': 4,
        Android: 5,
        '其他': 6
    };

    function sizeOf(bytes) {
        if (!bytes) return '';
        return (bytes / 1048576).toFixed(1) + ' MB';
    }

    // Strip Markdown for plain text copied into chat apps.
    function plainText(item) {
        const lines = String(item.body || '暂无更新说明。')
            .replace(/<!--[\s\S]*?-->/g, '')
            .replace(/\r\n?/g, '\n')
            .split('\n');
        const out = [];
        for (const raw of lines) {
            let line = raw.trimEnd()
                .replace(/^#{1,3}\s+/, '')
                .replace(/^[-*]\s+/, '· ')
                .replace(/`([^`]+)`/g, '$1')
                .replace(/\*\*([^*]+)\*\*/g, '$1');
            line = line.replace(/\[([^\]]+)\]\((https?:\/\/[^)\s]+)\)/g, (_, text, url) =>
                text === url ? text : text + '（' + url + '）');
            out.push(line);
        }
        return out.join('\n').replace(/\n{3,}/g, '\n\n').trim();
    }

    function copyInfo() {
        if (!release) return;
        const text = 'TCL ' + channelName(releaseChannel) + ' ' + release.tag_name + '\n'
            + '发布时间：' + (release.published_at || '').slice(0, 10) + '\n\n'
            + '更新内容：\n' + plainText(release) + '\n\n'
            + '下载：' + SITE;

        const done = ok => {
            copyBtn.textContent = ok ? '已复制' : '复制失败';
            setTimeout(() => { copyBtn.textContent = '复制版本'; }, 1800);
        };

        const fallback = () => {
            const area = document.createElement('textarea');
            area.value = text;
            area.style.position = 'fixed';
            area.style.opacity = '0';
            document.body.appendChild(area);
            area.select();
            let ok = false;
            try {
                ok = document.execCommand('copy');
            } catch (error) {
                ok = false;
            }
            area.remove();
            done(ok);
        };

        if (navigator.clipboard && navigator.clipboard.writeText) {
            navigator.clipboard.writeText(text).then(() => done(true), fallback);
        } else {
            fallback();
        }
    }

    function assetRow(href, os, name, size) {
        const row = document.createElement('a');
        row.className = 'dl-asset';
        row.href = href;
        row.target = '_blank';
        row.rel = 'noopener';

        const osEl = document.createElement('span');
        osEl.className = 'dl-os';
        osEl.textContent = os;

        const nameEl = document.createElement('span');
        nameEl.className = 'dl-name';
        nameEl.textContent = name;
        nameEl.title = name;

        const sizeEl = document.createElement('span');
        sizeEl.className = 'dl-size';
        sizeEl.textContent = size;

        const arrow = document.createElement('span');
        arrow.className = 'dl-arrow';
        arrow.setAttribute('aria-hidden', 'true');
        arrow.textContent = '↓';

        row.append(osEl, nameEl, sizeEl, arrow);
        return row;
    }

    function render() {
        const android = channel === 'android';
        const date = (release.published_at || '').slice(0, 10);

        title.textContent = (android ? '安卓版 ' : '电脑版 ') + release.tag_name;
        meta.textContent = [date, android ? '测试版' : '正式版'].filter(Boolean).join(' · ');
        setMarkdown(release.body || '暂无更新说明。');
        notes.hidden = false;
        resetNotes();
        copyBtn.disabled = false;
        copyBtn.textContent = '复制版本';
        assetsBox.replaceChildren();

        const files = (release.assets || [])
            .filter(asset => {
                if (!asset || !asset.name) return false;
                if (/\.(sha256|blockmap|yml|yaml)$/i.test(asset.name)) return false;
                if (android) return /\.apk$/i.test(asset.name);
                return !/\.apk$/i.test(asset.name) && !RETIRED.test(asset.name);
            })
            .sort((a, b) => {
                const order = (OS_ORDER[platformOf(a.name)] ?? 9) - (OS_ORDER[platformOf(b.name)] ?? 9);
                return order || a.name.localeCompare(b.name);
            });

        files.forEach(asset => {
            assetsBox.appendChild(assetRow(
                assetBase ? assetBase + asset.browser_download_url : asset.browser_download_url,
                platformOf(asset.name),
                asset.name,
                sizeOf(asset.size)
            ));
        });

        if (!files.length) {
            const empty = document.createElement('p');
            empty.className = 'dl-empty';
            empty.textContent = android
                ? '这个版本没有 APK。'
                : '暂无可下载文件。';
            assetsBox.appendChild(empty);
        }

        if (panel) panel.classList.remove('loading');
        switching = false;
    }

    async function loadNode(node) {
        const id = ++requestId;
        const picked = channel;

        release = null;
        releaseChannel = null;
        assetBase = '';
        copyBtn.disabled = true;
        copyBtn.textContent = '复制版本';
        title.textContent = '正在获取版本…';
        meta.textContent = '';
        setLog('');
        notes.hidden = true;
        resetNotes();
        assetsBox.replaceChildren();
        if (switching && panel) panel.classList.add('loading');

        try {
            const result = await loadChannel(node, picked);
            if (id !== requestId || picked !== channel) return;
            release = result.data;
            releaseChannel = picked;
            assetBase = result.base;

            if (!assetBase && node.base) {
                const direct = NODES.findIndex(item => !item.base);
                if (direct >= 0) nodeSelect.value = String(direct);
            }

            render();
        } catch (error) {
            if (id !== requestId || picked !== channel) return;
            title.textContent = '暂时无法获取版本';
            meta.textContent = '';
            setLog('线路 ' + node.name + ' 获取失败：' + (error.message || error)
                + '\n\n换个线路，或前往 GitHub Releases。');
            notes.hidden = false;
            notes.open = true;
            const link = document.createElement('a');
            link.className = 'dl-fallback';
            link.href = RELEASES;
            link.target = '_blank';
            link.rel = 'noopener';
            link.textContent = '前往 GitHub Releases';
            assetsBox.appendChild(link);
            if (panel) panel.classList.remove('loading');
            switching = false;
        }
    }

    function buildNodes() {
        nodeSelect.replaceChildren();
        NODES.forEach((node, index) => {
            const option = document.createElement('option');
            option.value = String(index);
            option.textContent = node.name;
            nodeSelect.appendChild(option);
        });
        nodeSelect.value = '0';
    }

    function setChannel(ch, load) {
        channel = ch;
        pcTab.setAttribute('aria-pressed', String(ch === 'pc'));
        androidTab.setAttribute('aria-pressed', String(ch === 'android'));
        placeSeg(ch);
        testBtn.disabled = false;
        testBtn.textContent = '测速';
        buildNodes();
        if (load) loadNode(NODES[0]);
    }

    // Slides the selection pill; the first placement after opening snaps without motion.
    function placeSeg(ch) {
        if (!seg) return;
        const target = ch === 'android' ? 'android' : 'pc';
        if (segPlaced) {
            seg.dataset.active = target;
            return;
        }
        seg.classList.add('no-anim');
        seg.dataset.active = target;
        segPlaced = true;
        requestAnimationFrame(() => seg.classList.remove('no-anim'));
    }

    function prefersReducedMotion() {
        return !!(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
    }

    // <details> flips instantly, so expand by measuring the log and animating its height.
    function toggleNotes() {
        const body = notes ? notes.querySelector('.dl-log') : null;
        if (!body) return;
        const open = !notes.open;

        if (notesAnim) {
            notesAnim.cancel();
            notesAnim = null;
        }
        if (prefersReducedMotion()) {
            notes.open = open;
            return;
        }

        if (open) notes.open = true;
        const height = body.getBoundingClientRect().height;

        const anim = body.animate(open
            ? [{ height: '0px', opacity: 0 }, { height: height + 'px', opacity: 1 }]
            : [{ height: height + 'px', opacity: 1 }, { height: '0px', opacity: 0 }], {
            duration: open ? 280 : 220,
            easing: open ? 'cubic-bezier(.34, .35, .2, 1)' : 'cubic-bezier(.4, 0, .2, 1)',
            fill: 'both'
        });

        notesAnim = anim;
        anim.onfinish = () => {
            if (!open) notes.open = false;
            anim.cancel();
            if (notesAnim === anim) notesAnim = null;
        };
    }

    function resetNotes() {
        if (notesAnim) {
            notesAnim.cancel();
            notesAnim = null;
        }
        if (notes) notes.open = false;
    }

    function isMobileSheet() {
        return window.matchMedia('(max-width: 620px)').matches;
    }

    function clamp(value, min, max) {
        return Math.min(Math.max(value, min), max);
    }

    // Center of the clicked control in viewport space.
    function centerOf(element) {
        if (!element || !element.getBoundingClientRect) return null;
        const box = element.getBoundingClientRect();
        if (!box.width && !box.height) return null;
        return { x: box.left + box.width / 2, y: box.top + box.height / 2 };
    }

    // Pins transform-origin on the button so the scale grows out of the button.
    function playOpen(source) {
        if (!sheet) return;
        if (!sheet.animate || prefersReducedMotion()) {
            sheet.style.transformOrigin = '';
            return;
        }

        if (sheet.getAnimations) {
            sheet.getAnimations().forEach(animation => animation.cancel());
        }

        const box = sheet.getBoundingClientRect();

        if (isMobileSheet()) {
            sheet.style.transformOrigin = '';
            sheet.animate([
                { offset: 0, opacity: 0, transform: 'translate3d(0, 56px, 0) scale(.99)' },
                { offset: .18, opacity: 1 },
                { offset: 1, opacity: 1, transform: 'translate3d(0, 0, 0) scale(1)' }
            ], {
                duration: 380,
                easing: 'cubic-bezier(.22, .72, .2, 1)',
                fill: 'both'
            });
            return;
        }

        const point = centerOf(source);
        // Offset from the sheet center, not its top-left: the sheet gets taller once
        // the release loads, and a px origin from the top would drift off the button.
        const dx = point ? clamp(point.x, 0, window.innerWidth) - (box.left + box.width / 2) : 0;
        const dy = point ? clamp(point.y, 0, window.innerHeight) - (box.top + box.height / 2) : 0;
        sheet.style.transformOrigin = point
            ? `calc(50% + ${dx.toFixed(1)}px) calc(50% + ${dy.toFixed(1)}px)`
            : '';

        sheet.animate([
            { offset: 0, opacity: 0, transform: 'scale(.3)' },
            { offset: .15, opacity: .85 },
            { offset: .35, opacity: 1 },
            { offset: 1, opacity: 1, transform: 'scale(1)' }
        ], {
            duration: 440,
            easing: 'cubic-bezier(.34, .35, .2, 1)',
            fill: 'both'
        });
    }

    function playClose(done) {
        if (!sheet || !sheet.animate || prefersReducedMotion()) {
            done();
            return;
        }

        let finished = false;
        const finish = () => {
            if (finished) return;
            finished = true;
            done();
        };

        const mobile = isMobileSheet();
        const animation = sheet.animate([
            { opacity: 1, transform: mobile ? 'translate3d(0, 0, 0) scale(1)' : 'scale(1)' },
            { opacity: 0, transform: mobile ? 'translate3d(0, 28px, 0) scale(.99)' : 'scale(.82)' }
        ], {
            duration: 200,
            easing: 'cubic-bezier(.4, 0, .6, 1)',
            fill: 'both'
        });

        animation.onfinish = finish;
        setTimeout(finish, 260);
    }

    function openModal(mode, source) {
        if (!modal.open) {
            closing = false;
            modal.classList.remove('closing');
            modal.classList.add('opening');
            modal.showModal();
            document.body.classList.add('modal-open');
            // Focus the sheet, not the close button: a dialog autofocus would leave the
            // × with a focus ring the moment the modal opens.
            if (sheet) sheet.focus({ preventScroll: true });
            playOpen(source);
            clearTimeout(openingTimer);
            openingTimer = setTimeout(() => modal.classList.remove('opening'), 560);
        }
        const device = detectDevice();
        let ch = device === 'android' ? 'android' : 'pc';
        if (mode === 'pc' || mode === 'android') ch = mode;
        setChannel(ch, true);
    }

    function closeModal() {
        if (!modal.open || closing) return;
        closing = true;
        modal.classList.add('closing');
        playClose(() => modal.close());
    }

    async function testNodes() {
        testBtn.disabled = true;
        testBtn.textContent = '测速中…';

        const options = [...nodeSelect.options];
        options.forEach((option, index) => {
            option.textContent = NODES[index].name + ' · 测试中';
        });

        let sample = null;
        try {
            const data = release && releaseChannel === channel
                ? release
                : (await loadChannel(NODES[0], channel)).data;
            const files = data.assets || [];
            const probe = files.find(asset => /\.sha256$/i.test(asset.name))
                || files.find(asset => channel === 'android'
                    ? /\.apk$/i.test(asset.name)
                    : !/\.apk$/i.test(asset.name) && !RETIRED.test(asset.name));
            if (probe) sample = probe.browser_download_url;
        } catch (error) {
            sample = null;
        }

        if (!sample) {
            options.forEach((option, index) => {
                option.textContent = NODES[index].name + ' · 不可用';
            });
            testBtn.disabled = false;
            testBtn.textContent = '重新测速';
            return;
        }

        await Promise.all(options.map(async (option, index) => {
            const node = NODES[index];
            if (!node) return;
            const url = node.base ? node.base + sample : sample;
            const start = performance.now();
            try {
                const response = await withTimeout(url, 8000);
                if (!response.ok) throw new Error('HTTP ' + response.status);
                option.textContent = node.name + ' · ' + Math.round(performance.now() - start) + ' ms';
            } catch (error) {
                option.textContent = node.name + ' · 不可用';
            }
        }));

        testBtn.disabled = false;
        testBtn.textContent = '重新测速';
    }

    const preset = new URLSearchParams(location.search).get('download');
    if (preset) {
        const mode = preset === 'mirror' ? 'pc' : preset;
        setTimeout(() => openModal(mode, document.getElementById('mainDownload')), 250);
    }

    const mainBtn = document.getElementById('mainDownload');
    if (mainBtn) {
        const device = detectDevice();
        mainBtn.textContent = device === 'android'
            ? '下载安卓版'
            : device === 'ios' ? '查看下载选项' : '下载 TCL';
    }

    document.querySelectorAll('[data-channel]').forEach(button => {
        button.addEventListener('click', event => {
            event.preventDefault();
            openModal(button.dataset.channel, button);
        });
    });

    closeBtn.addEventListener('click', closeModal);

    pcTab.addEventListener('click', () => {
        if (channel === 'pc') return;
        switching = true;
        setChannel('pc', true);
    });

    androidTab.addEventListener('click', () => {
        if (channel === 'android') return;
        switching = true;
        setChannel('android', true);
    });

    nodeSelect.addEventListener('change', () => {
        const node = NODES[Number(nodeSelect.value)] || NODES[0];
        loadNode(node);
    });

    testBtn.addEventListener('click', testNodes);
    copyBtn.addEventListener('click', copyInfo);

    const notesSummary = notes ? notes.querySelector('summary') : null;
    if (notesSummary) {
        notesSummary.addEventListener('click', event => {
            event.preventDefault();
            toggleNotes();
        });
    }

    modal.addEventListener('click', event => {
        if (event.target === modal) closeModal();
    });

    modal.addEventListener('cancel', event => {
        event.preventDefault();
        closeModal();
    });

    modal.addEventListener('close', () => {
        closing = false;
        clearTimeout(openingTimer);
        modal.classList.remove('opening', 'closing');
        if (sheet && sheet.getAnimations) {
            sheet.getAnimations().forEach(animation => animation.cancel());
        }
        if (sheet) sheet.style.transformOrigin = '';
        segPlaced = false;
        switching = false;
        if (panel) panel.classList.remove('loading');
        requestId += 1;
        document.body.classList.remove('modal-open');
    });
})();
