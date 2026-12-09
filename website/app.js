(function () {
    const topbar = document.getElementById('topbar');
    if (topbar) {
        const sync = () => {
            topbar.classList.toggle('scrolled', window.scrollY > 8);
        };
        sync();
        window.addEventListener('scroll', sync, { passive: true });
    }

    const root = document.documentElement;
    const themeToggle = document.getElementById('themeToggle');
    const themeMeta = document.querySelector('meta[name="theme-color"]');
    const darkMedia = window.matchMedia('(prefers-color-scheme: dark)');
    const storageKey = 'tcl-theme';
    let savedTheme = null;
    try { savedTheme = localStorage.getItem(storageKey); } catch (error) {}

    const syncTheme = theme => {
        root.dataset.theme = theme;
        if (themeToggle) {
            const dark = theme === 'dark';
            themeToggle.setAttribute('aria-label', dark ? '切换到亮色模式' : '切换到暗色模式');
            themeToggle.setAttribute('aria-pressed', String(dark));
            themeToggle.title = dark ? '切换到亮色模式' : '切换到暗色模式';
        }
        if (themeMeta) themeMeta.content = theme === 'dark' ? '#121410' : '#f3efe5';
    };

    syncTheme(root.dataset.theme || (darkMedia.matches ? 'dark' : 'light'));

    if (themeToggle) {
        themeToggle.addEventListener('click', () => {
            const next = root.dataset.theme === 'dark' ? 'light' : 'dark';
            const apply = () => {
                syncTheme(next);
                savedTheme = next;
                try { localStorage.setItem(storageKey, next); } catch (error) {}
            };

            if (document.startViewTransition && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
                document.startViewTransition(apply);
            } else {
                apply();
            }
        });
    }

    const followSystem = event => {
        if (savedTheme === 'light' || savedTheme === 'dark') return;
        syncTheme(event.matches ? 'dark' : 'light');
    };

    if (darkMedia.addEventListener) {
        darkMedia.addEventListener('change', followSystem);
    } else if (darkMedia.addListener) {
        darkMedia.addListener(followSystem);
    }

    const lines = [...document.querySelectorAll('.hero-title .type-line')];
    if (lines.length) {
        const copy = lines.map(line => line.dataset.text || line.textContent);
        const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

        if (reduced) {
            lines.forEach((line, index) => { line.textContent = copy[index]; });
        } else {
            const queue = [];
            let at = 0;

            lines.forEach((line, lineIndex) => {
                const ghost = document.createElement('span');
                ghost.className = 'type-ghost';
                ghost.textContent = copy[lineIndex];

                const typed = document.createElement('span');
                typed.className = 'type-chars';

                const fragment = document.createDocumentFragment();
                [...copy[lineIndex]].forEach(char => {
                    const node = document.createElement('span');
                    node.className = char === ' ' ? 'ch gap' : 'ch';
                    node.textContent = char;
                    fragment.appendChild(node);
                    queue.push({ node, at });
                    at += 44;
                });

                at += 220;
                typed.appendChild(fragment);
                line.replaceChildren(ghost, typed);
            });

            const start = performance.now() + 140;

            const frame = now => {
                while (queue.length && now - start >= queue[0].at) {
                    queue.shift().node.classList.add('on');
                }
                if (queue.length) requestAnimationFrame(frame);
            };

            requestAnimationFrame(frame);
        }
    }

    const targets = document.querySelectorAll('[data-reveal]');
    if (targets.length) {
        if ('IntersectionObserver' in window) {
            const observer = new IntersectionObserver(entries => {
                entries.forEach(entry => {
                    if (!entry.isIntersecting) return;
                    entry.target.classList.add('in');
                    observer.unobserve(entry.target);
                });
            }, { threshold: .08, rootMargin: '0px 0px -48px 0px' });
            targets.forEach(target => observer.observe(target));
        } else {
            targets.forEach(target => target.classList.add('in'));
        }
    }

    const lightbox = document.getElementById('lightbox');
    if (!lightbox) return;

    const preview = lightbox.querySelector('img');
    const count = document.getElementById('lightboxCount');
    const caption = document.getElementById('lightboxCaption');
    const shots = [...document.querySelectorAll('[data-zoom]')];
    let current = 0;

    function show(index) {
        if (!shots.length) return;
        current = (index + shots.length) % shots.length;
        const img = shots[current];
        preview.src = img.currentSrc || img.src;
        preview.alt = img.alt;
        if (count) count.textContent = (current + 1) + ' / ' + shots.length;
        if (caption) {
            const figure = img.closest('figure');
            const text = figure ? figure.querySelector('figcaption') : null;
            caption.textContent = text ? text.textContent : (img.alt || '');
        }
    }

    shots.forEach((img, index) => {
        img.tabIndex = 0;
        img.setAttribute('role', 'button');
        img.setAttribute('aria-label', '查看截图：' + img.alt);

        const open = () => {
            show(index);
            if (!lightbox.open) {
                lightbox.showModal();
                document.body.classList.add('modal-open');
            }
        };

        img.addEventListener('click', open);
        img.addEventListener('keydown', event => {
            if (event.key !== 'Enter' && event.key !== ' ') return;
            event.preventDefault();
            open();
        });
    });

    lightbox.querySelector('.lightbox-close').addEventListener('click', () => lightbox.close());

    lightbox.querySelectorAll('[data-lightbox]').forEach(button => {
        button.addEventListener('click', () => {
            show(current + (button.dataset.lightbox === 'next' ? 1 : -1));
        });
    });

    lightbox.addEventListener('click', event => {
        if (event.target === lightbox) lightbox.close();
    });

    window.addEventListener('keydown', event => {
        if (!lightbox.open) return;
        if (event.key === 'ArrowLeft') {
            event.preventDefault();
            show(current - 1);
        }
        if (event.key === 'ArrowRight') {
            event.preventDefault();
            show(current + 1);
        }
    });

    lightbox.addEventListener('close', () => {
        preview.removeAttribute('src');
        preview.alt = '';
        document.body.classList.remove('modal-open');
    });
})();
