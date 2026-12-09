// Minimal Markdown for release notes: headings, lists, bold, code and links.
(function () {
    function esc(s) {
        return s.replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
    }

    function inline(s) {
        return esc(s)
            .replace(/`([^`]+)`/g, '<code>$1</code>')
            .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
            .replace(/\[([^\]]+)\]\((https?:\/\/[^)\s]+)\)/g,
                '<a href="$2" target="_blank" rel="noopener">$1</a>');
    }

    window.renderMarkdown = function (md) {
        const lines = String(md || '').replace(/\r\n?/g, '\n').split('\n');
        const out = [];
        let inList = false;

        const closeList = () => {
            if (!inList) return;
            out.push('</ul>');
            inList = false;
        };

        for (const raw of lines) {
            const line = raw.trimEnd();
            const text = line.trim();
            if (!text) {
                closeList();
                continue;
            }

            const heading = /^(#{1,3})\s+(.*)$/.exec(text);
            if (heading) {
                closeList();
                const level = heading[1].length + 3;
                out.push('<h' + level + '>' + inline(heading[2]) + '</h' + level + '>');
                continue;
            }

            if (/^[-*]\s+/.test(text)) {
                if (!inList) {
                    out.push('<ul>');
                    inList = true;
                }
                out.push('<li>' + inline(text.replace(/^[-*]\s+/, '')) + '</li>');
                continue;
            }

            closeList();
            out.push('<p>' + inline(text) + '</p>');
        }

        closeList();
        return out.join('\n');
    };
})();
