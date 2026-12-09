// Filter math from Archis Vaze's liquid-glass (MIT).
// https://github.com/archisvaze/liquid-glass

(function () {
    'use strict';

    const svgRoot = document.getElementById('glassDefs');
    const targets = Array.from(document.querySelectorAll('.topbar, .btn'));
    if (!svgRoot || !targets.length) return;
    const chromium = /Chrome|Chromium|Edg|OPR/.test(navigator.userAgent);
    if (!chromium || !window.CSS || !CSS.supports('backdrop-filter', 'url(#lg-probe)')) return;

    const surface = value => Math.pow(1 - Math.pow(1 - value, 4), 0.25);
    const active = new WeakMap();
    const SVG_NS = 'http://www.w3.org/2000/svg';
    let uid = 0;

    function svgNode(name, attrs) {
        const node = document.createElementNS(SVG_NS, name);
        for (const key in attrs) node.setAttribute(key, attrs[key]);
        return node;
    }

    function profile(thickness, bezel, ior) {
        const steps = 96;
        const eta = 1 / ior;
        const values = new Float64Array(steps);

        for (let i = 0; i < steps; i++) {
            const x = i / steps;
            const y = surface(x);
            const delta = x < 1 ? 0.0001 : -0.0001;
            const slope = (surface(x + delta) - y) / delta;
            const length = Math.hypot(slope, 1);
            const nx = -slope / length;
            const ny = -1 / length;
            const dot = ny;
            const k = 1 - eta * eta * (1 - dot * dot);
            if (k < 0) continue;

            const root = Math.sqrt(k);
            const rx = -(eta * dot + root) * nx;
            const ry = eta - (eta * dot + root) * ny;
            values[i] = rx * ((y * bezel + thickness) / ry);
        }

        return values;
    }

    function displacementMap(width, height, radius, bezel, values) {
        const canvas = document.createElement('canvas');
        canvas.width = width;
        canvas.height = height;
        const context = canvas.getContext('2d');
        const image = context.createImageData(width, height);
        const data = image.data;

        for (let i = 0; i < data.length; i += 4) {
            data[i] = 128;
            data[i + 1] = 128;
            data[i + 3] = 255;
        }

        const limit = Math.max(...Array.from(values, Math.abs)) || 1;
        const r = Math.min(radius, width / 2, height / 2);
        const outer = (r + 1) * (r + 1);
        const inner = Math.max(r - bezel, 0) ** 2;
        const middleW = width - r * 2;
        const middleH = height - r * 2;
        const steps = values.length;

        for (let y1 = 0; y1 < height; y1++) {
            for (let x1 = 0; x1 < width; x1++) {
                const x = x1 < r ? x1 - r : x1 >= width - r ? x1 - r - middleW : 0;
                const y = y1 < r ? y1 - r : y1 >= height - r ? y1 - r - middleH : 0;
                const distanceSq = x * x + y * y;
                if (distanceSq > outer || distanceSq < inner) continue;

                const distance = Math.sqrt(distanceSq);
                const fromEdge = r - distance;
                const alpha = distanceSq < r * r
                    ? 1
                    : 1 - (distance - r) / (Math.sqrt(outer) - r);
                if (alpha <= 0 || distance === 0) continue;

                const at = Math.max(0, Math.min(((fromEdge / bezel) * steps) | 0, steps - 1));
                const shift = values[at] || 0;
                const dx = (-x / distance * shift) / limit;
                const dy = (-y / distance * shift) / limit;
                const offset = (y1 * width + x1) * 4;

                data[offset] = (128 + dx * 127 * alpha + 0.5) | 0;
                data[offset + 1] = (128 + dy * 127 * alpha + 0.5) | 0;
            }
        }

        context.putImageData(image, 0, 0);
        return { url: canvas.toDataURL(), scale: limit };
    }

    function specularMap(width, height, radius, bezel) {
        const canvas = document.createElement('canvas');
        canvas.width = width;
        canvas.height = height;
        const context = canvas.getContext('2d');
        const image = context.createImageData(width, height);
        const data = image.data;
        data.fill(0);

        const r = Math.min(radius, width / 2, height / 2);
        const outer = (r + 1) * (r + 1);
        const inner = Math.max(r - bezel, 0) ** 2;
        const middleW = width - r * 2;
        const middleH = height - r * 2;
        const lightX = Math.cos(Math.PI / 3);
        const lightY = Math.sin(Math.PI / 3);

        for (let y1 = 0; y1 < height; y1++) {
            for (let x1 = 0; x1 < width; x1++) {
                const x = x1 < r ? x1 - r : x1 >= width - r ? x1 - r - middleW : 0;
                const y = y1 < r ? y1 - r : y1 >= height - r ? y1 - r - middleH : 0;
                const distanceSq = x * x + y * y;
                if (distanceSq > outer || distanceSq < inner) continue;

                const distance = Math.sqrt(distanceSq);
                const fromEdge = r - distance;
                const alpha = distanceSq < r * r
                    ? 1
                    : 1 - (distance - r) / (Math.sqrt(outer) - r);
                if (alpha <= 0 || distance === 0) continue;

                const dot = Math.abs((x / distance) * lightX + (-y / distance) * lightY);
                const rim = Math.sqrt(Math.max(0, 1 - (1 - fromEdge) ** 2));
                const value = dot * rim;
                const color = (255 * value) | 0;
                const offset = (y1 * width + x1) * 4;

                data[offset] = color;
                data[offset + 1] = color;
                data[offset + 2] = color;
                data[offset + 3] = (color * value * alpha) | 0;
            }
        }

        context.putImageData(image, 0, 0);
        return canvas.toDataURL();
    }

    function render(element) {
        const box = element.getBoundingClientRect();
        const width = Math.round(box.width);
        const height = Math.round(box.height);
        if (width < 32 || height < 18) return;

        const style = getComputedStyle(element);
        const radius = Math.min(parseFloat(style.borderTopLeftRadius) || 0, width / 2, height / 2);
        const bezel = Math.max(1, Math.min(18, radius - 1, height / 2 - 1));
        const values = profile(60, bezel, 2.2);
        const map = displacementMap(width, height, radius, bezel, values);
        const specular = specularMap(width, height, radius, bezel * 2.4);
        const strength = element.classList.contains('topbar') ? 0.035 : 0.07;
        const id = 'lg-' + (++uid);

        const filter = svgNode('filter', {
            id,
            x: '-20%',
            y: '-20%',
            width: '140%',
            height: '140%',
            'color-interpolation-filters': 'sRGB'
        });

        const blur = svgNode('feGaussianBlur', {
            in: 'SourceGraphic',
            stdDeviation: '0.5',
            result: 'blurred'
        });
        const mapImage = svgNode('feImage', {
            href: map.url,
            x: 0,
            y: 0,
            width,
            height,
            preserveAspectRatio: 'none',
            result: 'map'
        });
        const warp = svgNode('feDisplacementMap', {
            in: 'blurred',
            in2: 'map',
            scale: (map.scale * strength).toFixed(2),
            xChannelSelector: 'R',
            yChannelSelector: 'G',
            result: 'warped'
        });
        const saturate = svgNode('feColorMatrix', {
            in: 'warped',
            type: 'saturate',
            values: '1.5',
            result: 'saturated'
        });
        const specularImage = svgNode('feImage', {
            href: specular,
            x: 0,
            y: 0,
            width,
            height,
            preserveAspectRatio: 'none',
            result: 'specular'
        });
        const lit = svgNode('feComposite', {
            in: 'saturated',
            in2: 'specular',
            operator: 'in',
            result: 'lit'
        });
        const fade = svgNode('feComponentTransfer', {
            in: 'specular',
            result: 'faded'
        });
        fade.appendChild(svgNode('feFuncA', { type: 'linear', slope: '0.58' }));
        const mixed = svgNode('feBlend', {
            in: 'lit',
            in2: 'warped',
            mode: 'normal',
            result: 'mixed'
        });
        const output = svgNode('feBlend', {
            in: 'faded',
            in2: 'mixed',
            mode: 'normal'
        });

        filter.append(blur, mapImage, warp, saturate, specularImage, lit, fade, mixed, output);

        const old = active.get(element);
        if (old) old.remove();
        svgRoot.appendChild(filter);
        active.set(element, filter);
        element.style.setProperty('--glass-filter', `url(#${id})`);
        element.classList.add('glass-on');
    }

    function watch(element) {
        let frame = 0;
        let timer = 0;
        const update = () => {
            clearTimeout(timer);
            timer = setTimeout(() => {
                cancelAnimationFrame(frame);
                frame = requestAnimationFrame(() => render(element));
            }, 120);
        };

        if ('ResizeObserver' in window) {
            new ResizeObserver(update).observe(element);
        } else {
            window.addEventListener('resize', update, { passive: true });
        }
        update();
    }

    const start = () => targets.forEach(watch);
    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', start, { once: true });
    } else {
        start();
    }
})();
