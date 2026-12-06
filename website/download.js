(function () {
    const REPO = 'Damianjiang/TCraft-Launcher';
    const API_LATEST = 'https://api.github.com/repos/' + REPO + '/releases/latest';
    const API_RELEASES = 'https://api.github.com/repos/' + REPO + '/releases?per_page=30';
    const RELEASES = 'https://github.com/' + REPO + '/releases';
    const SITE_DOWNLOAD = 'https://damianjiang.github.io/TCraft-Launcher/';
    const ANDROID_TAG = /-android$/i;

    // 能代理 GitHub API 与产物的加速节点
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
    // 已停用的资产留在 Release 供老安装更新，官网与节点下载不显示
    const RETIRED = /(\.command|\.zip)(\.sha256)?$/i;
    const step1 = document.getElementById('dlStep1');
    const step2 = document.getElementById('dlStep2');
    const step3 = document.getElementById('dlStep3');
    const nodesBox = document.getElementById('dlNodes');
    const title = document.getElementById('dlTitle');
    const meta = document.getElementById('dlMeta');
    const log = document.getElementById('dlLog');
    const assetsBox = document.getElementById('dlAssets');
    const detectEl = document.getElementById('dlDetect');
    const step2Title = document.getElementById('dlStep2Title');
    const step2Hint = document.getElementById('dlStep2Hint');
    const testBtn = document.getElementById('dlTest');
    const backBtn = document.getElementById('dlBack');
    const copyBtn = document.getElementById('dlCopy');
    const switchBtn = document.getElementById('dlSwitch');
    let release = null;
    let releaseChannel = 'pc';
    let channel = 'pc';
    let selectedNode = null;
    const cache = new Map();

    function detectDevice() {
        const ua = navigator.userAgent || '';
        if (/Android/i.test(ua) && !/Windows Phone/i.test(ua)) return 'android';
        if (/iPhone|iPad|iPod/i.test(ua)) return 'ios';
        return 'pc';
    }

    function channelName(ch) {
        return ch === 'android' ? '安卓版' : '电脑版';
    }

    function show(step) {
        [step1, step2, step3].forEach(s => s.hidden = s !== step);
        modal.querySelector('.dl-dialog').scrollTop = 0;
    }

    function updateDetect() {
        const device = detectDevice();
        if (device === 'android') {
            detectEl.textContent = '检测到 Android 设备，已为你选择安卓版。';
        } else if (device === 'ios') {
            detectEl.textContent = '检测到 iOS 设备，暂未提供 iOS 版，可选电脑版或查看其他下载选项。';
        } else {
            detectEl.textContent = '检测到桌面设备，默认选择电脑版。';
        }
    }

    function open(mode) {
        modal.classList.add('open');
        modal.setAttribute('aria-hidden', 'false');
        document.body.classList.add('locked');
        updateDetect();
        const device = detectDevice();
        if (mode === 'pc' || mode === 'android') {
            startChannel(mode);
        } else if (mode === 'auto') {
            if (device === 'android') startChannel('android');
            else show(step1);
        } else {
            show(step1);
        }
    }

    function close() {
        modal.classList.remove('open');
        modal.setAttribute('aria-hidden', 'true');
        document.body.classList.remove('locked');
    }

    function withTimeout(url, ms) {
        const ctl = new AbortController();
        const timer = setTimeout(() => ctl.abort(), ms);
        return fetch(url, { signal: ctl.signal, cache: 'no-store' })
            .finally(() => clearTimeout(timer));
    }

    function latestAndroid(list) {
        const items = (Array.isArray(list) ? list : [])
            .filter(r => r && r.tag_name && ANDROID_TAG.test(r.tag_name));
        items.sort((a, b) => String(b.published_at || '').localeCompare(String(a.published_at || '')));
        return items[0] || null;
    }

    async function loadChannel(node, ch) {
        const key = ch + '|' + node.name;
        if (cache.has(key)) return cache.get(key);
        const api = ch === 'android' ? API_RELEASES : API_LATEST;
        const urls = [];
        if (node.base) urls.push(node.base + api);
        urls.push(api);
        let lastError = null;
        for (const url of urls) {
            try {
                const resp = await withTimeout(url, 12000);
                if (!resp.ok) throw new Error('HTTP ' + resp.status);
                const data = await resp.json();
                const found = ch === 'android' ? latestAndroid(data) : data;
                if (!found || !found.tag_name) {
                    throw new Error(ch === 'android' ? '暂未找到安卓版发布' : '返回内容不完整');
                }
                cache.set(key, found);
                return found;
            } catch (e) {
                lastError = e;
            }
        }
        throw lastError || new Error('获取版本信息失败');
    }

    function platformOf(name) {
        if (/\.apk$/i.test(name)) return 'Android';
        if (/-win\.exe$/i.test(name)) return 'Windows';
        if (/-linux\.sh$/i.test(name)) return 'Linux';
        if (/\.jar$/i.test(name)) return 'macOS / 通用';
        if (/\.deb$/i.test(name)) return 'Debian / Ubuntu';
        return '其他';
    }

    function sizeOf(bytes) {
        if (!bytes) return '';
        return (bytes / 1048576).toFixed(1) + ' MB';
    }

    // 复制给群里转发的纯文本 Markdown 语法剥掉 只留内容
    function plainText(r) {
        const lines = String(r.body || '该版本未填写更新日志。')
            .replace(/<!--[\s\S]*?-->/g, '')
            .replace(/\r\n?/g, '\n')
            .split('\n');
        const out = [];
        for (const raw of lines) {
            let t = raw.trimEnd()
                .replace(/^#{1,3}\s+/, '')
                .replace(/^[-*]\s+/, '· ')
                .replace(/`([^`]+)`/g, '$1')
                .replace(/\*\*([^*]+)\*\*/g, '$1');
            t = t.replace(/\[([^\]]+)\]\((https?:\/\/[^)\s]+)\)/g, (m, text, url) =>
                text === url ? text : text + '（' + url + '）');
            out.push(t);
        }
        return out.join('\n').replace(/\n{3,}/g, '\n\n').trim();
    }

    function copyInfo() {
        if (!release) return;
        const text = 'TCraft Launcher ' + channelName(releaseChannel) + ' ' + release.tag_name + '\n'
            + '发布时间：' + (release.published_at || '').slice(0, 10) + '\n\n'
            + '更新内容：\n' + plainText(release) + '\n\n'
            + '下载：' + SITE_DOWNLOAD;
        const done = ok => {
            copyBtn.textContent = ok ? '已复制' : '复制失败，请手动复制';
            setTimeout(() => { copyBtn.textContent = '复制版本信息'; }, 1800);
        };
        const fallback = () => {
            const ta = document.createElement('textarea');
            ta.value = text;
            ta.style.position = 'fixed';
            ta.style.opacity = '0';
            document.body.appendChild(ta);
            ta.select();
            let ok = false;
            try { ok = document.execCommand('copy'); } catch (e) { ok = false; }
            ta.remove();
            done(ok);
        };
        if (navigator.clipboard && navigator.clipboard.writeText) {
            navigator.clipboard.writeText(text).then(() => done(true), fallback);
        } else {
            fallback();
        }
    }

    function render(node) {
        releaseChannel = channel;
        const android = channel === 'android';
        title.textContent = (android ? '安卓版最新版本 ' : '电脑版最新版本 ') + release.tag_name;
        meta.textContent = (release.published_at || '').slice(0, 10) + ' 发布 · ' + (android ? '测试版' : '正式版');
        log.innerHTML = renderMarkdown(release.body || '该版本未填写更新日志。');
        copyBtn.disabled = false;
        copyBtn.textContent = '复制版本信息';
        switchBtn.textContent = android ? '切换为电脑版' : '切换为安卓版';
        assetsBox.innerHTML = '';
        const assets = (release.assets || [])
            .filter(a => {
                if (/\.sha256$/i.test(a.name)) return false;
                if (android) return /\.apk$/i.test(a.name);
                return !/\.apk$/i.test(a.name) && !RETIRED.test(a.name);
            });
        const sorted = assets.slice().sort((a, b) => a.name.localeCompare(b.name));
        sorted.forEach(asset => {
            const a = document.createElement('a');
            a.className = 'dl-asset';
            a.href = node.base ? node.base + asset.browser_download_url : asset.browser_download_url;
            a.target = '_blank';
            a.rel = 'noopener';
            a.innerHTML = '<span class="dl-os">' + platformOf(asset.name) + '</span>'
                + '<span class="dl-name">' + asset.name + '</span>'
                + '<span class="dl-size">' + sizeOf(asset.size) + '</span>';
            assetsBox.appendChild(a);
        });
        if (!sorted.length) {
            const p = document.createElement('p');
            p.className = 'dl-empty';
            p.textContent = android
                ? '这个版本没有 APK 产物，请前往 GitHub Releases 查看。'
                : '这个版本没有可下载的产物。';
            assetsBox.appendChild(p);
        }
        show(step3);
    }

    async function pick(node, btn) {
        const reqChannel = channel;
        selectedNode = node;
        [...nodesBox.querySelectorAll('.dl-node')].forEach(n => n.classList.remove('selected'));
        if (btn) btn.classList.add('selected');
        copyBtn.disabled = true;
        title.textContent = '正在获取' + channelName(reqChannel) + '版本信息…';
        meta.textContent = '';
        log.textContent = '正在通过 ' + node.name + ' 读取' + channelName(reqChannel) + '最新版本，请稍候。';
        assetsBox.innerHTML = '';
        show(step3);
        try {
            release = await loadChannel(node, reqChannel);
            if (reqChannel !== channel) return;
            render(node);
        } catch (e) {
            if (reqChannel !== channel) return;
            title.textContent = '获取失败';
            log.textContent = '无法读取最新版本：' + (e.message || e)
                + '\n\n可以点下面的按钮直接前往 GitHub Releases。';
            assetsBox.innerHTML = '';
            const a = document.createElement('a');
            a.className = 'dl-asset';
            a.href = RELEASES;
            a.target = '_blank';
            a.rel = 'noopener';
            a.innerHTML = '<span class="dl-os">GitHub</span><span class="dl-name">前往 Releases 页面</span><span class="dl-size"></span>';
            assetsBox.appendChild(a);
        }
    }

    function buildNodes() {
        nodesBox.innerHTML = '';
        NODES.forEach(node => {
            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = 'dl-node';
            btn.innerHTML = '<span class="dl-node-name">' + node.name + '</span>'
                + '<span class="dl-node-ping">未测速</span>';
            btn.addEventListener('click', () => pick(node, btn));
            nodesBox.appendChild(btn);
        });
    }

    function startChannel(ch) {
        channel = ch;
        selectedNode = null;
        release = null;
        step2Title.textContent = '选择加速节点 · ' + channelName(ch);
        step2Hint.textContent = ch === 'android'
            ? '点节点读取安卓版最新测试版；测速会比较延迟。'
            : '点节点读取电脑版最新正式版；测速会比较延迟。';
        buildNodes();
        show(step2);
    }

    async function testNodes() {
        testBtn.disabled = true;
        testBtn.textContent = '测速中…';
        if (!release || releaseChannel !== channel) {
            try {
                release = await loadChannel(NODES[0], channel);
                releaseChannel = channel;
            } catch (e) {
                // 测速失败按超时处理
            }
        }
        const visible = (release && release.assets ? release.assets : [])
            .filter(a => !RETIRED.test(a.name));
        const probe = visible.find(a => /\.sha256$/i.test(a.name))
            || visible.find(a => channel === 'android' ? /\.apk$/i.test(a.name) : !/\.apk$/i.test(a.name))
            || { browser_download_url: RELEASES };
        const sample = probe.browser_download_url;
        const rows = [...nodesBox.querySelectorAll('.dl-node')];
        await Promise.all(rows.map(async (row, i) => {
            const node = NODES[i];
            const ping = row.querySelector('.dl-node-ping');
            const url = node.base ? node.base + sample : sample;
            const start = performance.now();
            try {
                await withTimeout(url, 8000);
                ping.textContent = Math.round(performance.now() - start) + ' ms';
                ping.classList.add('ok');
            } catch (e) {
                ping.textContent = '不可用';
                ping.classList.add('bad');
            }
        }));
        testBtn.disabled = false;
        testBtn.textContent = '重新测速';
    }

    const params = new URLSearchParams(location.search);
    if (params.get('download')) {
        const step = params.get('download');
        const mode = step === 'mirror' ? 'pc' : step;
        setTimeout(() => open(mode), 300);
    }

    const mainBtn = document.getElementById('mainDownload');
    if (mainBtn) {
        const device = detectDevice();
        mainBtn.textContent = device === 'android' ? '下载安卓版'
            : device === 'ios' ? '查看下载选项' : '下载电脑版';
    }

    document.querySelectorAll('[data-channel]').forEach(btn => {
        btn.addEventListener('click', e => {
            e.preventDefault();
            open(btn.dataset.channel);
        });
    });
    document.getElementById('dlClose').addEventListener('click', close);
    document.getElementById('dlGithub').addEventListener('click', () => {
        window.open(RELEASES, '_blank', 'noopener');
        close();
    });
    document.getElementById('dlPc').addEventListener('click', () => startChannel('pc'));
    document.getElementById('dlAndroid').addEventListener('click', () => startChannel('android'));
    backBtn.addEventListener('click', () => show(step1));
    testBtn.addEventListener('click', testNodes);
    copyBtn.addEventListener('click', copyInfo);
    switchBtn.addEventListener('click', () => startChannel(channel === 'android' ? 'pc' : 'android'));
    modal.addEventListener('click', e => {
        if (e.target === modal) close();
    });
    document.addEventListener('keydown', e => {
        if (e.key === 'Escape' && modal.classList.contains('open')) close();
    });
})();
